package com.improvementsolutions.service.inventory;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import com.improvementsolutions.model.Business;
import com.improvementsolutions.model.inventory.*;
import com.improvementsolutions.model.inventory.enums.MovementType;
import com.improvementsolutions.model.inventory.enums.OutputStatus;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.repository.inventory.*;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class InventoryOutputService {
    
    private final InventoryOutputRepository outputRepository;
    private final InventoryVariantRepository variantRepository;
    private final InventoryMovementRepository movementRepository;
    private final InventoryLotRepository lotRepository;
    private final BusinessRepository businessRepository;
    private final InventoryAuthorizationService authService;
    private final InventoryEntryRepository entryRepository;
    private final PlatformTransactionManager transactionManager;
    
    /**
     * Crear una nueva salida de inventario.
     * Si el número ya es de esta empresa, no inserta otra vez.
     * Si el índice viejo choca con otra empresa, guarda con el siguiente número libre
     * en una transacción nueva. Un 409 de número no vuelve al navegador.
     */
    public InventoryOutput create(String ruc, InventoryOutput output) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        String desiredNumber = output.getOutputNumber() != null ? output.getOutputNumber().trim() : null;
        if (desiredNumber != null && !desiredNumber.isEmpty()) {
            InventoryOutput existing = outputRepository
                    .findByBusinessIdAndOutputNumber(business.getId(), desiredNumber)
                    .orElse(null);
            if (existing != null) {
                InventoryOutput marker = new InventoryOutput();
                marker.setId(existing.getId());
                marker.setOutputNumber(existing.getOutputNumber());
                marker.setStatus(existing.getStatus());
                marker.setAlreadyRegistered(true);
                return marker;
            }
        }

        String number = ensureUniqueOutputNumber(business, desiredNumber);
        RuntimeException last = null;
        for (int attempt = 0; attempt < 6; attempt++) {
            final String useNumber = number;
            try {
                InventoryOutput saved = writeNew().execute(status -> insertFresh(business, output, desiredNumber, useNumber));
                if (saved == null) {
                    throw new IllegalArgumentException("No se pudo registrar la salida");
                }
                return saved;
            } catch (RuntimeException ex) {
                if (!isDuplicateOutputNumber(ex) || attempt == 5) {
                    throw ex;
                }
                last = ex;
                number = nextNumberAfterCollision(business, number);
            }
        }
        throw last != null ? last : new IllegalArgumentException("No se pudo registrar la salida");
    }

    private TransactionTemplate writeNew() {
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        return template;
    }

    private InventoryOutput insertFresh(Business business, InventoryOutput source, String desiredNumber, String useNumber) {
        InventoryOutput output = new InventoryOutput();
        output.setOutputNumber(useNumber);
        output.setOutputDate(source.getOutputDate());
        output.setOutputType(normalizeOutputTypeForPersistence(source.getOutputType()));
        output.setEmployeeId(source.getEmployeeId());
        output.setArea(source.getArea());
        output.setProject(source.getProject());
        output.setReturnDate(source.getReturnDate());
        output.setAuthorizedBy(source.getAuthorizedBy());
        output.setDocumentImage(source.getDocumentImage());
        output.setStatus(source.getStatus() != null ? source.getStatus() : OutputStatus.BORRADOR);
        String notes = source.getNotes();
        if (desiredNumber != null && !desiredNumber.isBlank() && !desiredNumber.equals(useNumber)) {
            String info = "[DOC_ORIGINAL:" + desiredNumber + "]";
            notes = notes == null || notes.isBlank() ? info : (notes + " " + info);
        }
        output.setNotes(notes);
        output.setBusiness(business);

        if (source.getDetails() != null) {
            for (InventoryOutputDetail src : source.getDetails()) {
                InventoryOutputDetail d = new InventoryOutputDetail();
                d.setOutput(output);
                Long vId = src.getVariant() != null ? src.getVariant().getId() : null;
                if (vId == null) {
                    throw new IllegalArgumentException("Detalle de salida sin variante");
                }
                InventoryVariant vRef = variantRepository.getReferenceById(vId);
                if (vRef.getProduct() == null || vRef.getProduct().getBusiness() == null
                        || !vRef.getProduct().getBusiness().getId().equals(business.getId())) {
                    throw new IllegalArgumentException("La variante no pertenece a la empresa");
                }
                d.setVariant(vRef);
                d.setQuantity(src.getQuantity());
                d.setUnitCost(src.getUnitCost());
                d.setTotalCost(src.getTotalCost());
                if (d.getTotalCost() == null && d.getQuantity() != null && d.getUnitCost() != null) {
                    d.setTotalCost(d.getQuantity().multiply(d.getUnitCost()));
                }
                d.setLotNumber(src.getLotNumber());
                d.setWarehouseLocation(src.getWarehouseLocation());
                d.setItemCondition(src.getItemCondition());
                d.setNotes(src.getNotes());
                d.setIssuedSize(src.getIssuedSize());
                d.setDepartmentId(src.getDepartmentId());
                d.setSalePrice(src.getSalePrice());
                d.setDiscountAmount(src.getDiscountAmount());
                output.getDetails().add(d);
            }
        }

        assertEnoughStock(output);
        InventoryOutput saved = outputRepository.save(output);
        if (saved.getStatus() == OutputStatus.CONFIRMADO) {
            processOutputDetails(saved);
        }
        return saved;
    }

    private boolean isDuplicateOutputNumber(Throwable ex) {
        Throwable cursor = ex;
        while (cursor != null) {
            if (cursor instanceof DataIntegrityViolationException) {
                String message = String.valueOf(cursor.getMessage()).toLowerCase();
                if (message.contains("output_number") || message.contains("uk_inventory_outputs_business_number")) {
                    return true;
                }
            }
            String message = cursor.getMessage() == null ? "" : cursor.getMessage().toLowerCase();
            if (message.contains("output_number") && (message.contains("duplicate") || message.contains("unique"))) {
                return true;
            }
            cursor = cursor.getCause();
        }
        return false;
    }

    /** Siguiente número de la misma empresa. No reutiliza la serie SAL- de otra compañía. */
    private String nextNumberAfterCollision(Business business, String rejected) {
        String upper = rejected == null ? "" : rejected.trim().toUpperCase();
        String ownPrefix = outputPrefix(business, LocalDate.now().getYear());
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("^([A-Z0-9]{2,6}-SAL-\\d{4}-)(\\d+)$").matcher(upper);
        if (!matcher.matches() || !upper.startsWith(ownPrefix)) {
            return allocateNextConsecutive(business, LocalDate.now().getYear());
        }
        String prefix = matcher.group(1);
        int next = Integer.parseInt(matcher.group(2));
        for (int guard = 0; guard < 9999; guard++) {
            next++;
            String candidate = prefix + String.format("%04d", next);
            if (!outputRepository.existsByBusinessIdAndOutputNumber(business.getId(), candidate)) {
                return candidate;
            }
        }
        return allocateNextConsecutive(business, LocalDate.now().getYear());
    }

    /**
     * Corrige una salida que sigue en BORRADOR. No mueve stock.
     * El número de documento no cambia.
     */
    @Transactional
    public InventoryOutput updateDraft(String ruc, Long outputId, InventoryOutput incoming) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        InventoryOutput output = outputRepository.findById(outputId)
            .orElseThrow(() -> new IllegalArgumentException("Salida de inventario no encontrada"));
        if (output.getBusiness() == null || !output.getBusiness().getId().equals(business.getId())) {
            throw new AccessDeniedException("La salida no pertenece a la empresa seleccionada");
        }
        if (output.getStatus() != OutputStatus.BORRADOR) {
            throw new IllegalArgumentException("Solo se puede corregir una entrega que aún no está validada");
        }
        if (incoming.getOutputDate() != null) output.setOutputDate(incoming.getOutputDate());
        output.setEmployeeId(incoming.getEmployeeId());
        output.setArea(incoming.getArea());
        output.setProject(incoming.getProject());
        output.setReturnDate(incoming.getReturnDate());
        output.setAuthorizedBy(incoming.getAuthorizedBy());
        output.setNotes(incoming.getNotes());
        if (incoming.getOutputType() != null && !incoming.getOutputType().isBlank()) {
            output.setOutputType(normalizeOutputTypeForPersistence(incoming.getOutputType()));
        }
        output.getDetails().clear();
        if (incoming.getDetails() != null) {
            for (InventoryOutputDetail d : incoming.getDetails()) {
                d.setId(null);
                d.setOutput(output);
                Long vId = (d.getVariant() != null) ? d.getVariant().getId() : null;
                if (vId == null) {
                    throw new IllegalArgumentException("Detalle de salida sin variante");
                }
                InventoryVariant vRef = variantRepository.getReferenceById(vId);
                if (vRef.getProduct() == null || vRef.getProduct().getBusiness() == null
                    || !vRef.getProduct().getBusiness().getId().equals(business.getId())) {
                    throw new IllegalArgumentException("La variante no pertenece a la empresa");
                }
                d.setVariant(vRef);
                if (d.getTotalCost() == null && d.getQuantity() != null && d.getUnitCost() != null) {
                    d.setTotalCost(d.getQuantity().multiply(d.getUnitCost()));
                }
                output.getDetails().add(d);
            }
        }
        if (output.getDetails().isEmpty()) {
            throw new IllegalArgumentException("La entrega debe tener al menos un producto");
        }
        assertEnoughStock(output);
        return outputRepository.save(output);
    }

    /** No guarda la salida si la cantidad pedida supera lo que hay en bodega. */
    private void assertEnoughStock(InventoryOutput output) {
        if (output.getDetails() == null || output.getDetails().isEmpty()) {
            return;
        }
        java.util.Map<Long, BigDecimal> byVariant = new java.util.HashMap<>();
        java.util.Map<String, BigDecimal> byLot = new java.util.HashMap<>();
        for (InventoryOutputDetail detail : output.getDetails()) {
            Long variantId = detail.getVariant() != null ? detail.getVariant().getId() : null;
            if (variantId == null) {
                throw new IllegalArgumentException("Detalle de salida sin variante");
            }
            BigDecimal qty = detail.getQuantity() != null ? detail.getQuantity() : BigDecimal.ZERO;
            byVariant.merge(variantId, qty, BigDecimal::add);
            if (detail.getLotNumber() != null && !detail.getLotNumber().isBlank()) {
                byLot.merge(variantId + "|" + detail.getLotNumber().trim(), qty, BigDecimal::add);
            }
        }
        for (java.util.Map.Entry<Long, BigDecimal> entry : byVariant.entrySet()) {
            InventoryVariant variant = variantRepository.findById(entry.getKey())
                    .orElseThrow(() -> new IllegalArgumentException("Variante no encontrada"));
            BigDecimal current = variant.getCurrentQty() != null ? variant.getCurrentQty() : BigDecimal.ZERO;
            if (current.compareTo(entry.getValue()) < 0) {
                throw new IllegalArgumentException("No se puede guardar porque no hay stock.");
            }
        }
        if (output.getBusiness() == null) {
            return;
        }
        for (java.util.Map.Entry<String, BigDecimal> entry : byLot.entrySet()) {
            int split = entry.getKey().indexOf('|');
            Long variantId = Long.valueOf(entry.getKey().substring(0, split));
            String lotNumber = entry.getKey().substring(split + 1);
            InventoryVariant variant = variantRepository.getReferenceById(variantId);
            InventoryLot lot = lotRepository.findByBusinessIdAndVariantIdAndLotNumber(
                    output.getBusiness().getId(), variant.getId(), lotNumber
            ).orElseThrow(() -> new IllegalArgumentException("No se puede guardar porque no hay stock."));
            BigDecimal lotQty = lot.getCurrentQty() != null ? lot.getCurrentQty() : BigDecimal.ZERO;
            if (lotQty.compareTo(entry.getValue()) < 0) {
                throw new IllegalArgumentException("No se puede guardar porque no hay stock.");
            }
        }
    }
    
    private String ensureUniqueOutputNumber(Business business, String preferred) {
        String prefix = outputPrefix(business, LocalDate.now().getYear());
        String base = preferred != null ? preferred.trim().toUpperCase() : "";
        // Vacío, formato viejo o número genérico SAL-AAAA-#### de otra empresa → serie propia.
        if (base.isEmpty() || looksLikeLegacyTimestampNumber(base) || !base.startsWith(prefix)) {
            return allocateNextConsecutive(business, LocalDate.now().getYear());
        }
        if (!outputRepository.existsByBusinessIdAndOutputNumber(business.getId(), base)) {
            return base;
        }
        return allocateNextConsecutive(business, LocalDate.now().getYear());
    }

    private boolean looksLikeLegacyTimestampNumber(String value) {
        String v = value.toUpperCase();
        // SAL-20260831-203045
        return v.matches("^SAL-\\d{8}-\\d{4,6}$");
    }

    /**
     * Consecutivo de esta empresa: MCO-SAL-2026-0001. Las iniciales salen del nombre
     * (Maquinarias y Constructora Olvera → MCO). Otra empresa no comparte esa serie.
     */
    public String nextOutputNumber(String ruc) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        return allocateNextConsecutive(business, LocalDate.now().getYear());
    }

    private String outputPrefix(Business business, int year) {
        return companyCode(business) + "-SAL-" + year + "-";
    }

    /**
     * Siglas de la empresa. Si tiene nombre corto de 2 a 6 letras, se usa ese (ORT).
     * Si no, la inicial de cada palabra importante: Maquinarias y Constructora Olvera → MCO.
     * Una sola palabra usa sus 3 primeras letras.
     */
    private String companyCode(Business business) {
        String shortName = business.getNameShort() == null ? "" : business.getNameShort().trim();
        if (shortName.matches("(?i)[A-Za-z]{2,4}")) {
            return shortName.toUpperCase(java.util.Locale.ROOT);
        }
        String source = business.getName() == null ? "" : business.getName();
        String normalized = java.text.Normalizer.normalize(source, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toUpperCase(java.util.Locale.ROOT);
        normalized = normalized
                .replaceAll("\\bS\\.?\\s*A\\.?\\b", " ")
                .replaceAll("\\bS\\.?\\s*A\\.?\\s*S\\.?\\b", " ")
                .replaceAll("\\bC\\.?\\s*A\\.?\\b", " ")
                .replaceAll("\\b(LTDA|CIA|SOCIEDAD|ANONIMA)\\b", " ");
        java.util.Set<String> skip = java.util.Set.of("Y", "E", "DE", "DEL", "LA", "LAS", "LOS", "EL", "SA", "SAS", "CIA", "LTDA", "CA");
        String[] words = normalized.split("[^A-Z0-9]+");
        java.util.List<String> kept = new java.util.ArrayList<>();
        for (String word : words) {
            if (word == null || word.isBlank() || skip.contains(word)) continue;
            kept.add(word);
        }
        if (kept.size() >= 2) {
            StringBuilder code = new StringBuilder();
            for (String word : kept) {
                code.append(word.charAt(0));
                if (code.length() == 4) break;
            }
            return code.toString();
        }
        if (kept.size() == 1) {
            String word = kept.get(0);
            return word.length() <= 3 ? word : word.substring(0, 3);
        }
        return "EMP";
    }

    private String allocateNextConsecutive(Business business, int year) {
        Long businessId = business.getId();
        String prefix = outputPrefix(business, year);
        List<String> existing = outputRepository.findOutputNumbersByBusinessIdAndPrefix(businessId, prefix);
        int max = 0;
        for (String num : existing) {
            if (num == null) continue;
            String upper = num.trim().toUpperCase();
            if (!upper.startsWith(prefix)) continue;
            String tail = upper.substring(prefix.length());
            try {
                int n = Integer.parseInt(tail);
                if (n > max) max = n;
            } catch (NumberFormatException ignored) {}
        }
        int next = max + 1;
        String candidate = prefix + String.format("%04d", next);
        int guard = 0;
        while (outputRepository.existsByBusinessIdAndOutputNumber(businessId, candidate) && guard < 9999) {
            next++;
            candidate = prefix + String.format("%04d", next);
            guard++;
        }
        return candidate;
    }
    
    /**
     * Procesar detalles de salida: actualizar stock, movimientos y lotes
     */
    private void processOutputDetails(InventoryOutput output) {
        for (InventoryOutputDetail detail : output.getDetails()) {
            Long variantId = detail.getVariant() != null ? detail.getVariant().getId() : null;
            if (variantId == null) {
                throw new IllegalArgumentException("Detalle de salida sin variante");
            }
            InventoryVariant variant = variantRepository.findById(variantId)
                .orElseThrow(() -> new IllegalArgumentException("Variante no encontrada"));
            if (!variant.getProduct().getBusiness().getId().equals(output.getBusiness().getId())) {
                throw new IllegalArgumentException("La variante no pertenece a la empresa");
            }
            
            // Validar stock disponible
            BigDecimal currentQty = variant.getCurrentQty() != null ? variant.getCurrentQty() : BigDecimal.ZERO;
            if (currentQty.compareTo(detail.getQuantity()) < 0) {
                throw new IllegalArgumentException("No se puede guardar porque no hay stock.");
            }
            
            // 1. ACTUALIZAR STOCK DE VARIANTE
            BigDecimal newQty = currentQty.subtract(detail.getQuantity());
            variant.setCurrentQty(newQty);
            variantRepository.save(variant);
            
            // 2. REGISTRAR MOVIMIENTO EN KARDEX
            InventoryMovement movement = new InventoryMovement();
            movement.setBusiness(output.getBusiness());
            movement.setVariant(variant);
            movement.setMovementDate(output.getOutputDate().atStartOfDay());
            movement.setMovementType(MovementType.SALIDA);
            movement.setDocumentType(output.getOutputType() != null ? output.getOutputType() : "SALIDA");
            movement.setDocumentNumber(output.getOutputNumber());
            movement.setQuantity(detail.getQuantity().negate()); // Negativo para salidas
            movement.setQty(detail.getQuantity().intValue() * -1); // Campo legacy
            movement.setUnitCost(detail.getUnitCost());
            movement.setBalanceQty(newQty);
            movement.setBalanceCost(variant.getUnitCost());
            movement.setReferenceId(output.getId());
            movement.setNotes(detail.getNotes());
            movement.setCreatedBy(output.getAuthorizedBy());
            movementRepository.save(movement);
            
            // 3. GESTIÓN DE LOTES (si aplica)
            if (detail.getLotNumber() != null && !detail.getLotNumber().isEmpty()) {
                processLotForOutput(output.getBusiness(), variant, detail);
            }
        }
    }
    
    /**
     * Actualizar lote para salida
     */
    private void processLotForOutput(Business business, InventoryVariant variant, InventoryOutputDetail detail) {
        InventoryLot lot = lotRepository.findByBusinessIdAndVariantIdAndLotNumber(
            business.getId(), variant.getId(), detail.getLotNumber()
        ).orElseThrow(() -> new IllegalArgumentException("Lote no encontrado: " + detail.getLotNumber()));
        
        // Validar stock en lote
        BigDecimal lotQty = lot.getCurrentQty() != null ? lot.getCurrentQty() : BigDecimal.ZERO;
        if (lotQty.compareTo(detail.getQuantity()) < 0) {
            throw new IllegalArgumentException("No se puede guardar porque no hay stock.");
        }
        
        // Actualizar cantidad en lote
        lot.setCurrentQty(lotQty.subtract(detail.getQuantity()));
        lotRepository.save(lot);
    }
    
    /**
     * Listar salidas
     */
    @Transactional(readOnly = true)
    public List<InventoryOutput> list(String ruc) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        List<InventoryOutput> list = outputRepository.findByBusinessIdOrderByOutputDateDesc(business.getId());
        hydrateForRead(list);
        return list;
    }
    
    /**
     * Buscar por rango de fechas
     */
    @Transactional(readOnly = true)
    public List<InventoryOutput> findByDateRange(String ruc, LocalDate startDate, LocalDate endDate) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        List<InventoryOutput> list = outputRepository.findByBusinessAndDateRange(business.getId(), startDate, endDate);
        hydrateForRead(list);
        return list;
    }
    
    /**
     * Buscar por tipo de salida
     */
    @Transactional(readOnly = true)
    public List<InventoryOutput> findByType(String ruc, String outputType) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        String type = normalizeOutputTypeForPersistence(outputType);
        List<InventoryOutput> list = outputRepository.findByBusinessIdAndOutputTypeOrderByOutputDateDesc(business.getId(), type);
        hydrateForRead(list);
        return list;
    }

    /** Tipos de salida asignados a la empresa (dinámicos). */
    @Transactional(readOnly = true)
    public List<java.util.Map<String, Object>> listOutputTypesForBusiness(String ruc) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        if (business.getInventoryOutputTypes() != null) {
            business.getInventoryOutputTypes().size();
        }
        List<java.util.Map<String, Object>> out = new java.util.ArrayList<>();
        if (business.getInventoryOutputTypes() == null) {
            return out;
        }
        business.getInventoryOutputTypes().stream()
                .filter(t -> t != null && !Boolean.FALSE.equals(t.getActive()))
                .sorted((a, b) -> String.valueOf(a.getName()).compareToIgnoreCase(String.valueOf(b.getName())))
                .forEach(t -> {
                    java.util.Map<String, Object> m = new java.util.HashMap<>();
                    m.put("id", t.getId());
                    m.put("name", t.getName());
                    m.put("description", t.getDescription());
                    out.add(m);
                });
        return out;
    }

    /**
     * Compatibilidad: catálogo por nombre ("Préstamo de herramienta") → código legacy (PRESTAMO).
     */
    private String normalizeOutputTypeForPersistence(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("El tipo de salida es obligatorio");
        }
        String trimmed = raw.trim();
        String key = java.text.Normalizer.normalize(trimmed, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toUpperCase(java.util.Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
        return switch (key) {
            case "EPP_TRABAJADOR",
                 "ENTREGA_DE_EPP_A_TRABAJADOR",
                 "ENTREGA_EPP_A_TRABAJADOR" -> "EPP_TRABAJADOR";
            case "PRESTAMO",
                 "PRESTAMO_DE_HERRAMIENTA" -> "PRESTAMO";
            case "CONSUMO_AREA",
                 "CONSUMO_DE_PROYECTO/AREA",
                 "CONSUMO_DE_PROYECTO_AREA" -> "CONSUMO_AREA";
            case "BAJA",
                 "BAJA_DE_PRODUCTOS" -> "BAJA";
            case "VENTA",
                 "VENTA_DE_PRODUCTO" -> "VENTA";
            case "DESCUENTO_TRABAJADOR",
                 "DESCUENTO_A_TRABAJADOR_(NOMINA)",
                 "DESCUENTO_A_TRABAJADOR_NOMINA" -> "DESCUENTO_TRABAJADOR";
            default -> {
                // Quitar caracteres no alfanuméricos del key por si vino con paréntesis
                String compact = key.replaceAll("[^A-Z0-9_]", "");
                yield switch (compact) {
                    case "ENTREGADEEPPATRABAJADOR" -> "EPP_TRABAJADOR";
                    case "PRESTAMODEHERRAMIENTA" -> "PRESTAMO";
                    case "CONSUMODEPROYECTOAREA" -> "CONSUMO_AREA";
                    case "BAJADEPRODUCTOS" -> "BAJA";
                    case "VENTADEPRODUCTO" -> "VENTA";
                    case "DESCUENTOATRABAJADORNOMINA" -> "DESCUENTO_TRABAJADOR";
                    default -> trimmed.length() > 80 ? trimmed.substring(0, 80) : trimmed;
                };
            }
        };
    }

    /** Proveedor de la última entrada confirmada de la variante. Vacío si no hay. */
    public String latestSupplierName(Long variantId) {
        if (variantId == null) return null;
        try {
            String name = entryRepository.findLatestSupplierName(variantId);
            return name == null ? null : name.trim();
        } catch (Exception ex) {
            return null;
        }
    }

    /** Carga detalles, variante y producto mientras la sesión sigue abierta. */
    private void hydrateForRead(List<InventoryOutput> list) {
        if (list == null) return;
        for (InventoryOutput output : list) {
            if (output == null || output.getDetails() == null) continue;
            for (InventoryOutputDetail detail : output.getDetails()) {
                if (detail == null || detail.getVariant() == null) continue;
                detail.getVariant().getCode();
                detail.getVariant().getImage();
                detail.getVariant().getGeneralSpecs();
                detail.getVariant().getDescription();
                detail.getVariant().getTechSheetPdf();
                if (detail.getVariant().getProduct() != null) {
                    detail.getVariant().getProduct().getName();
                    detail.getVariant().getProduct().getImage();
                }
            }
        }
    }

    /**
     * Buscar por trabajador
     */
    @Transactional(readOnly = true)
    public List<InventoryOutput> findByEmployee(String ruc, Long employeeId) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        List<InventoryOutput> list = outputRepository.findByBusinessIdAndEmployeeIdOrderByOutputDateDesc(business.getId(), employeeId);
        hydrateForRead(list);
        return list;
    }
    
    /**
     * Confirmar una salida existente (procesa stock y kardex)
     */
    @Transactional
    public InventoryOutput confirm(String ruc, Long outputId) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        InventoryOutput output = outputRepository.findById(outputId)
            .orElseThrow(() -> new IllegalArgumentException("Salida de inventario no encontrada"));
        if (!output.getBusiness().getId().equals(business.getId())) {
            throw new AccessDeniedException("La salida no pertenece a la empresa seleccionada");
        }
        if (output.getStatus() != OutputStatus.CONFIRMADO) {
            output.setStatus(OutputStatus.CONFIRMADO);
            // Asegurar que detalles estén cargados en esta transacción
            output.getDetails().size();
            processOutputDetails(output);
            output = outputRepository.save(output);
        }
        return output;
    }

    /**
     * Marca un préstamo (u otra salida) como ya devuelto.
     */
    @Transactional
    public InventoryOutput markReturned(String ruc, Long outputId, Long returnEntryId) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        InventoryOutput output = outputRepository.findById(outputId)
            .orElseThrow(() -> new IllegalArgumentException("Salida de inventario no encontrada"));
        if (!output.getBusiness().getId().equals(business.getId())) {
            throw new AccessDeniedException("La salida no pertenece a la empresa seleccionada");
        }
        if (!Boolean.TRUE.equals(output.getReturned())) {
            output.setReturned(true);
            output.setReturnedAt(LocalDateTime.now());
            if (returnEntryId != null) {
                output.setReturnEntryId(returnEntryId);
            }
            output = outputRepository.save(output);
        }
        return output;
    }

    /**
     * Elimina una salida que todavía no confirmó stock.
     * Una salida confirmada no se borra: ya descontó bodega.
     */
    @Transactional
    public void deleteDraft(String ruc, Long outputId) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        InventoryOutput output = outputRepository.findById(outputId)
            .orElseThrow(() -> new IllegalArgumentException("Salida de inventario no encontrada"));
        if (output.getBusiness() == null || !business.getId().equals(output.getBusiness().getId())) {
            throw new AccessDeniedException("La salida no pertenece a la empresa seleccionada");
        }
        if (output.getStatus() == OutputStatus.CONFIRMADO
                && output.getDocumentImage() != null
                && !output.getDocumentImage().isBlank()) {
            throw new IllegalArgumentException("No se puede eliminar una entrega que ya tiene el PDF firmado.");
        }
        if (output.getStatus() == OutputStatus.CONFIRMADO) {
            restoreConfirmedStock(output);
        }
        if (output.getDetails() != null) {
            output.getDetails().clear();
        }
        outputRepository.delete(output);
    }

    /** Devuelve a bodega lo que descontó una salida confirmada y quita esas líneas del kardex. */
    private void restoreConfirmedStock(InventoryOutput output) {
        if (output.getDetails() != null) {
            for (InventoryOutputDetail detail : output.getDetails()) {
                if (detail == null || detail.getVariant() == null || detail.getVariant().getId() == null) continue;
                InventoryVariant variant = variantRepository.findById(detail.getVariant().getId()).orElse(null);
                if (variant == null || detail.getQuantity() == null) continue;
                BigDecimal current = variant.getCurrentQty() != null ? variant.getCurrentQty() : BigDecimal.ZERO;
                variant.setCurrentQty(current.add(detail.getQuantity()));
                variantRepository.save(variant);
                if (detail.getLotNumber() != null && !detail.getLotNumber().isBlank()) {
                    lotRepository.findByBusinessIdAndVariantIdAndLotNumber(
                            output.getBusiness().getId(), variant.getId(), detail.getLotNumber()
                    ).ifPresent(lot -> {
                        BigDecimal lotQty = lot.getCurrentQty() != null ? lot.getCurrentQty() : BigDecimal.ZERO;
                        lot.setCurrentQty(lotQty.add(detail.getQuantity()));
                        lotRepository.save(lot);
                    });
                }
            }
        }
        if (output.getOutputNumber() != null && !output.getOutputNumber().isBlank()) {
            List<InventoryMovement> moves = movementRepository.findSalidasByDocumentNumber(output.getOutputNumber());
            if (moves != null && !moves.isEmpty()) {
                movementRepository.deleteAll(moves);
            }
        }
    }

    /**
     * Anula una salida en BORRADOR (no toca stock).
     */
    @Transactional
    public InventoryOutput cancel(String ruc, Long outputId) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        InventoryOutput output = outputRepository.findById(outputId)
            .orElseThrow(() -> new IllegalArgumentException("Salida de inventario no encontrada"));
        if (!output.getBusiness().getId().equals(business.getId())) {
            throw new AccessDeniedException("La salida no pertenece a la empresa seleccionada");
        }
        if (output.getStatus() == OutputStatus.CONFIRMADO) {
            throw new IllegalArgumentException("No se puede anular una salida confirmada desde este flujo (ya afectó stock)");
        }
        if (output.getStatus() != OutputStatus.ANULADO) {
            output.setStatus(OutputStatus.ANULADO);
            output = outputRepository.save(output);
        }
        return output;
    }

    /**
     * Actualiza la ruta del documento (PDF/imagen) asociado a la salida
     */
    @Transactional
    public InventoryOutput updateDocumentImage(String ruc, Long outputId, String documentPath) {
        Business business = authService.requireBusinessForRucAndCurrentUser(ruc);
        InventoryOutput output = outputRepository.findById(outputId)
            .orElseThrow(() -> new IllegalArgumentException("Salida de inventario no encontrada"));
        if (!output.getBusiness().getId().equals(business.getId())) {
            throw new AccessDeniedException("La salida no pertenece a la empresa seleccionada");
        }
        output.setDocumentImage(documentPath);
        return outputRepository.save(output);
    }
}
