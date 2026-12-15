package com.improvementsolutions.controller.inventory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.improvementsolutions.model.inventory.InventoryOutput;
import com.improvementsolutions.model.inventory.InventoryOutputDetail;
import com.improvementsolutions.service.inventory.InventoryOutputService;

import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/inventory/{ruc}/outputs")
@RequiredArgsConstructor
public class InventoryOutputController {
    
    private final InventoryOutputService outputService;
    
    /**
     * Siguiente número de salida consecutivo del año: SAL-2026-0001
     * GET /api/inventory/{ruc}/outputs/next-number
     */
    @GetMapping("/next-number")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','USER')")
    public ResponseEntity<Map<String, String>> nextNumber(@PathVariable String ruc) {
        String number = outputService.nextOutputNumber(ruc);
        return ResponseEntity.ok(Map.of("outputNumber", number));
    }

    /**
     * Crear nueva salida de inventario
     * POST /api/inventory/{ruc}/outputs
     */
    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    public ResponseEntity<Map<String, Object>> create(@PathVariable String ruc, @RequestBody InventoryOutput output) {
        InventoryOutput created = outputService.create(ruc, output);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("id", created.getId());
        body.put("outputNumber", created.getOutputNumber());
        body.put("status", created.getStatus() != null ? created.getStatus().name() : null);
        body.put("alreadyExists", created.isAlreadyRegistered());
        if (created.isAlreadyRegistered()) {
            body.put("message", "La salida " + created.getOutputNumber()
                    + " ya está registrada en esta empresa. Sigue en la lista y el formulario queda abierto.");
        }
        return ResponseEntity.ok(body);
    }
    
    /**
     * Listar todas las salidas
     * GET /api/inventory/{ruc}/outputs
     */
    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','USER')")
    public ResponseEntity<List<Map<String, Object>>> list(@PathVariable String ruc) {
        List<InventoryOutput> outputs = outputService.list(ruc);
        return ResponseEntity.ok(toDtoList(outputs));
    }
    
    /**
     * Buscar salidas por rango de fechas
     * GET /api/inventory/{ruc}/outputs/search?startDate=2024-01-01&endDate=2024-12-31
     */
    @GetMapping("/search")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','USER')")
    public ResponseEntity<List<Map<String, Object>>> searchByDateRange(
        @PathVariable String ruc,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
        @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate
    ) {
        List<InventoryOutput> outputs = outputService.findByDateRange(ruc, startDate, endDate);
        return ResponseEntity.ok(toDtoList(outputs));
    }
    
    /**
     * Tipos de salida asignados a la empresa
     * GET /api/inventory/{ruc}/outputs/types
     */
    @GetMapping("/types")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','USER')")
    public ResponseEntity<List<Map<String, Object>>> outputTypes(@PathVariable String ruc) {
        return ResponseEntity.ok(outputService.listOutputTypesForBusiness(ruc));
    }

    /**
     * Buscar salidas por tipo
     * GET /api/inventory/{ruc}/outputs/type/{outputType}
     */
    @GetMapping("/type/{outputType}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','USER')")
    public ResponseEntity<List<Map<String, Object>>> findByType(
        @PathVariable String ruc,
        @PathVariable String outputType
    ) {
        List<InventoryOutput> outputs = outputService.findByType(ruc, outputType);
        return ResponseEntity.ok(toDtoList(outputs));
    }
    
    /**
     * Buscar salidas por trabajador
     * GET /api/inventory/{ruc}/outputs/employee/{employeeId}
     */
    @GetMapping("/employee/{employeeId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','USER')")
    public ResponseEntity<List<Map<String, Object>>> findByEmployee(
        @PathVariable String ruc,
        @PathVariable Long employeeId
    ) {
        List<InventoryOutput> outputs = outputService.findByEmployee(ruc, employeeId);
        return ResponseEntity.ok(toDtoList(outputs));
    }

    /**
     * Corrige una salida en BORRADOR (trabajador, productos, cantidades). No mueve stock.
     * PUT /api/inventory/{ruc}/outputs/{outputId}
     */
    @PutMapping("/{outputId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    public ResponseEntity<Map<String, Object>> updateDraft(
        @PathVariable String ruc,
        @PathVariable Long outputId,
        @RequestBody InventoryOutput output
    ) {
        InventoryOutput updated = outputService.updateDraft(ruc, outputId, output);
        return ResponseEntity.ok(Map.of(
            "id", updated.getId(),
            "outputNumber", updated.getOutputNumber(),
            "status", updated.getStatus() != null ? updated.getStatus().name() : null
        ));
    }

    /**
     * Actualizar documento (PDF/imagen) asociado a la salida
     * PATCH /api/inventory/{ruc}/outputs/{outputId}/document
     */
    @PatchMapping("/{outputId}/document")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    public ResponseEntity<Map<String, Object>> updateDocument(
        @PathVariable String ruc,
        @PathVariable Long outputId,
        @RequestBody java.util.Map<String, String> body
    ) {
        String path = null;
        if (body != null) {
            path = body.get("documentPath");
            if (path == null || path.isBlank()) {
                path = body.get("documentImage");
            }
        }
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("documentPath requerido");
        }
        InventoryOutput updated = outputService.updateDocumentImage(ruc, outputId, path);
        return ResponseEntity.ok(Map.of(
            "id", updated.getId(),
            "documentImage", updated.getDocumentImage(),
            "status", updated.getStatus() != null ? updated.getStatus().name() : null
        ));
    }

    /**
     * Confirmar una salida (procesa stock)
     * PATCH /api/inventory/{ruc}/outputs/{outputId}/confirm
     */
    @PatchMapping("/{outputId}/confirm")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    public ResponseEntity<Map<String, Object>> confirm(
        @PathVariable String ruc,
        @PathVariable Long outputId
    ) {
        InventoryOutput confirmed = outputService.confirm(ruc, outputId);
        return ResponseEntity.ok(Map.of(
            "id", confirmed.getId(),
            "outputNumber", confirmed.getOutputNumber(),
            "status", confirmed.getStatus() != null ? confirmed.getStatus().name() : null
        ));
    }

    /**
     * Marcar salida/préstamo como ya devuelto
     * PATCH /api/inventory/{ruc}/outputs/{outputId}/returned
     */
    @PatchMapping("/{outputId}/returned")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    public ResponseEntity<Map<String, Object>> markReturned(
        @PathVariable String ruc,
        @PathVariable Long outputId,
        @RequestBody(required = false) Map<String, Object> body
    ) {
        Long returnEntryId = null;
        if (body != null && body.get("returnEntryId") != null) {
            returnEntryId = Long.valueOf(String.valueOf(body.get("returnEntryId")));
        }
        InventoryOutput updated = outputService.markReturned(ruc, outputId, returnEntryId);
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("id", updated.getId());
        res.put("outputNumber", updated.getOutputNumber());
        res.put("returned", Boolean.TRUE.equals(updated.getReturned()));
        res.put("returnEntryId", updated.getReturnEntryId());
        return ResponseEntity.ok(res);
    }

    /**
     * Elimina una salida pendiente. No borra una confirmada.
     * DELETE /api/inventory/{ruc}/outputs/{outputId}
     */
    @DeleteMapping("/{outputId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN','ADMIN','MANAGER','USER')")
    public ResponseEntity<Void> delete(
        @PathVariable String ruc,
        @PathVariable Long outputId
    ) {
        outputService.deleteDraft(ruc, outputId);
        return ResponseEntity.noContent().build();
    }

    /**
     * Anular salida en BORRADOR
     * PATCH /api/inventory/{ruc}/outputs/{outputId}/cancel
     */
    @PatchMapping("/{outputId}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'MANAGER')")
    public ResponseEntity<Map<String, Object>> cancel(
        @PathVariable String ruc,
        @PathVariable Long outputId
    ) {
        InventoryOutput cancelled = outputService.cancel(ruc, outputId);
        return ResponseEntity.ok(Map.of(
            "id", cancelled.getId(),
            "outputNumber", cancelled.getOutputNumber(),
            "status", cancelled.getStatus() != null ? cancelled.getStatus().name() : null
        ));
    }

    private List<Map<String, Object>> toDtoList(List<InventoryOutput> outputs) {
        List<Map<String, Object>> dto = new ArrayList<>();
        if (outputs == null) return dto;
        for (InventoryOutput o : outputs) {
            if (o == null) continue;
            try {
                dto.add(toDto(o));
            } catch (Exception ignored) {
                // Se omite la salida que no se puede leer y se siguen las demás.
            }
        }
        return dto;
    }

    private Map<String, Object> toDto(InventoryOutput o) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", o.getId());
        m.put("outputNumber", o.getOutputNumber());
        m.put("outputDate", o.getOutputDate());
        m.put("outputType", o.getOutputType());
        m.put("employeeId", o.getEmployeeId());
        m.put("area", o.getArea());
        m.put("project", o.getProject());
        m.put("returnDate", o.getReturnDate());
        m.put("returned", Boolean.TRUE.equals(o.getReturned()));
        m.put("returnedAt", o.getReturnedAt());
        m.put("returnEntryId", o.getReturnEntryId());
        m.put("authorizedBy", o.getAuthorizedBy());
        m.put("documentImage", o.getDocumentImage());
        m.put("notes", o.getNotes());
        m.put("status", o.getStatus() != null ? o.getStatus().name() : null);
        m.put("createdAt", o.getCreatedAt());
        m.put("updatedAt", o.getUpdatedAt());

        List<Map<String, Object>> details = new ArrayList<>();
        try {
            if (o.getDetails() != null) {
                for (InventoryOutputDetail d : o.getDetails()) {
                    if (d == null) continue;
                    details.add(toDetailDto(d));
                }
            }
        } catch (Exception ignored) {
            // Una línea dañada no debe tumbar el listado ni el PDF de la empresa.
        }
        m.put("details", details);
        return m;
    }

    private Map<String, Object> toDetailDto(InventoryOutputDetail d) {
        Map<String, Object> dm = new LinkedHashMap<>();
        dm.put("id", d.getId());
        Long variantId = null;
        String variantCode = null;
        String productName = null;
        String productImage = null;
        String generalSpecs = null;
        String techSheetPdf = null;
        String supplierName = null;
        String minUseTime = null;
        try {
            if (d.getVariant() != null) {
                variantId = d.getVariant().getId();
                variantCode = d.getVariant().getCode();
                productImage = d.getVariant().getImage();
                generalSpecs = d.getVariant().getGeneralSpecs();
                if (generalSpecs == null || generalSpecs.isBlank()) {
                    generalSpecs = d.getVariant().getDescription();
                }
                techSheetPdf = d.getVariant().getTechSheetPdf();
                supplierName = outputService.latestSupplierName(variantId);
                if (d.getVariant().getProduct() != null) {
                    productName = d.getVariant().getProduct().getName();
                    minUseTime = d.getVariant().getProduct().getMinUseTime();
                    if (productImage == null || productImage.isBlank()) {
                        productImage = d.getVariant().getProduct().getImage();
                    }
                }
            }
        } catch (Exception ignored) {}
        dm.put("variantId", variantId);
        dm.put("variantCode", variantCode);
        dm.put("productName", productName);
        dm.put("productImage", productImage);
        dm.put("generalSpecs", generalSpecs);
        dm.put("techSheetPdf", techSheetPdf);
        dm.put("supplierName", supplierName);
        dm.put("minUseTime", minUseTime);
        dm.put("quantity", d.getQuantity());
        dm.put("unitCost", d.getUnitCost());
        dm.put("totalCost", d.getTotalCost());
        dm.put("lotNumber", d.getLotNumber());
        dm.put("warehouseLocation", d.getWarehouseLocation());
        dm.put("itemCondition", d.getItemCondition());
        dm.put("notes", d.getNotes());
        dm.put("issuedSize", d.getIssuedSize());
        dm.put("departmentId", d.getDepartmentId());
        return dm;
    }
}
