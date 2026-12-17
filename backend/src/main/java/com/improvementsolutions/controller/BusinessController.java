package com.improvementsolutions.controller;

import com.improvementsolutions.model.*;
import com.improvementsolutions.dto.UserResponseDto;
import com.improvementsolutions.dto.business.BusinessListDto;
import com.improvementsolutions.dto.user.CreateUserDto;
import com.improvementsolutions.service.BusinessService;
import com.improvementsolutions.service.UserAdminAuthorizationService;
import com.improvementsolutions.service.UserService;
import com.improvementsolutions.repository.IessRepository;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.repository.ContractorBlockRepository;
import com.improvementsolutions.repository.ContractorCompanyRepository;
import com.improvementsolutions.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

 import java.time.LocalDateTime;
 import java.util.ArrayList;
 import java.util.Collection;
 import java.util.HashMap;
 import java.util.List;
 import java.util.Map;
 import java.util.Set;
 import java.util.Optional;
 import java.util.stream.Collectors;
 import java.util.stream.Stream;

@RestController
@RequestMapping("/api/businesses")
@RequiredArgsConstructor
@Slf4j
public class BusinessController {

    private final BusinessService businessService;
    private final UserService userService;
    private final IessRepository iessRepository;
    private final BusinessRepository businessRepository;
    private final ContractorCompanyRepository contractorCompanyRepository;
    private final ContractorBlockRepository contractorBlockRepository;
    private final RoleRepository roleRepository;
    private final com.improvementsolutions.service.ExpiryNotificationService expiryNotificationService;
    private final com.improvementsolutions.service.BirthdayGreetingNotificationService birthdayGreetingNotificationService;
    private final UserAdminAuthorizationService userAdminAuthorizationService;
    private final com.improvementsolutions.repository.UserRepository userRepository;

    // Endpoints para el administrador
    @GetMapping("/admin/dashboard")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> getDashboardData() {
        Map<String, Object> dashboard = new HashMap<>();
        dashboard.put("totalBusinesses", businessService.countActiveBusinesses());
        dashboard.put("recentBusinesses", businessService.findByRegistrationDateRange(
            LocalDateTime.now().minusDays(30), LocalDateTime.now()));
        dashboard.put("activeBusinesses", businessService.findAllActiveBusinesses());
        return ResponseEntity.ok(dashboard);
    }

    /**
     * Crea un administrador de empresa (usuario con ROLE_ADMIN asociado a una empresa específica).
     * Solo el SUPER_ADMIN puede usar este endpoint.
     */
    @PostMapping("/admin/{businessId}/admins")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Transactional
    public ResponseEntity<UserResponseDto> createBusinessAdmin(
            @PathVariable Long businessId,
            @RequestBody @jakarta.validation.Valid CreateUserDto createUserDto) {

        // 1) Verificar que la empresa exista
        Business business = businessService.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        // 2) Construir usuario base
        User user = new User();
        user.setName(createUserDto.getName());
        user.setEmail(createUserDto.getEmail());
        user.setPhone(createUserDto.getPhone());
        user.setUsername(createUserDto.getUsername());
        user.setPassword(createUserDto.getPassword());
        user.setActive(true);

        // 3) Asignar rol ROLE_ADMIN únicamente
        java.util.Set<Role> roles = new java.util.HashSet<>();
        Role adminRole = roleRepository.findByName("ROLE_ADMIN")
                .orElseThrow(() -> new RuntimeException("Rol ROLE_ADMIN no encontrado"));
        roles.add(adminRole);
        user.setRoles(roles);

        // 4) Asociar usuario a la empresa
        user.addBusiness(business);

        // 5) Persistir usando el servicio estándar (encripta contraseña, setea timestamps, etc.)
        User saved = userService.create(user);

        return ResponseEntity.status(HttpStatus.CREATED).body(new UserResponseDto(saved));
    }

    /**
     * Promueve un usuario existente a ROLE_ADMIN y lo asocia a una empresa específica.
     * Solo el SUPER_ADMIN puede usar este endpoint.
     */
    @PutMapping("/admin/{businessId}/admins/{userId}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    @Transactional
    public ResponseEntity<UserResponseDto> promoteUserToBusinessAdmin(
            @PathVariable Long businessId,
            @PathVariable Long userId) {

        Business business = businessService.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        User user = userService.findById(userId)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));

        // Agregar ROLE_ADMIN si no lo tiene
        Role adminRole = roleRepository.findByName("ROLE_ADMIN")
                .orElseThrow(() -> new RuntimeException("Rol ROLE_ADMIN no encontrado"));
        if (!user.getRoles().contains(adminRole)) {
            user.addRole(adminRole);
        }

        // Asociar a la empresa si no está ya asociado
        if (!user.getBusinesses().contains(business)) {
            user.addBusiness(business);
        }

        // Los cambios se persisten automáticamente al final de la transacción (dirty checking)
        return ResponseEntity.ok(new UserResponseDto(user));
    }
    
    @GetMapping("/admin/search")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<List<Business>> searchBusinesses(@RequestParam String term) {
        return ResponseEntity.ok(businessService.searchBusinesses(term));
    }
    
    @PutMapping("/admin/{businessId}/toggle-status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Void> toggleBusinessStatus(@PathVariable Long businessId) {
        businessService.toggleBusinessStatus(businessId);
        return ResponseEntity.ok().build();
    }
    
    @PutMapping("/admin/{businessId}/configurations")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Business> updateBusinessConfigurations(
            @PathVariable Long businessId,
            @RequestBody Map<String, Object> configurations) {
        
        Business business = businessService.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        try {
            @SuppressWarnings("unchecked")
            Set<Department> departments = configurations.get("departments") != null ? 
                (Set<Department>) configurations.get("departments") : 
                business.getDepartments();
            
            @SuppressWarnings("unchecked")
            Set<Iess> iessItems = configurations.get("iessItems") != null ? 
                (Set<Iess>) configurations.get("iessItems") : 
                business.getIessItems();
            
            @SuppressWarnings("unchecked")
            Set<Position> positions = configurations.get("positions") != null ? 
                (Set<Position>) configurations.get("positions") : 
                business.getPositions();
            
            // Manejar empresa contratista
            ContractorCompany contractorCompany = null;
            if (configurations.get("contractorCompany") != null) {
                @SuppressWarnings("unchecked")
                Map<String, Object> contractorData = (Map<String, Object>) configurations.get("contractorCompany");
                if (contractorData.get("id") != null) {
                    Long contractorId = Long.valueOf(contractorData.get("id").toString());
                    contractorCompany = contractorCompanyRepository.findById(contractorId).orElse(null);
                }
            }
            
            // Manejar bloques de empresa contratista
            List<ContractorBlock> contractorBlocks = new ArrayList<>();
            if (configurations.get("contractorBlocks") != null) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> blocksData = (List<Map<String, Object>>) configurations.get("contractorBlocks");
                for (Map<String, Object> blockData : blocksData) {
                    if (blockData.get("id") != null) {
                        Long blockId = Long.valueOf(blockData.get("id").toString());
                        contractorBlockRepository.findById(blockId).ifPresent(contractorBlocks::add);
                    }
                }
            }
            
            Business updatedBusiness = businessService.updateBusinessConfigurations(
                businessId, 
                departments, 
                iessItems, 
                positions,
                contractorCompany,
                contractorBlocks
            );
            
            return ResponseEntity.ok(updatedBusiness);
        } catch (ClassCastException e) {
            throw new RuntimeException("Error al procesar las configuraciones: " + e.getMessage());
        } catch (Exception e) {
            throw new RuntimeException("Error al actualizar configuraciones: " + e.getMessage());
        }
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'USER', 'MANAGER')")
    public ResponseEntity<List<BusinessListDto>> getAllBusinesses() {
        List<Business> businesses = businessService.findAll();
        List<BusinessListDto> dtos = businesses.stream()
                .map(BusinessListDto::fromEntity)
                .collect(Collectors.toList());
        return ResponseEntity.ok(dtos);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'USER', 'MANAGER')")
    public ResponseEntity<Business> getBusinessById(@PathVariable Long id) {
        return businessService.findByIdWithAllRelations(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/{id}/admin")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getBusinessAdminDetails(@PathVariable Long id) {
        Business business = businessService.findByIdWithAllRelations(id)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        // Crear respuesta personalizada con todos los datos incluidos
        Map<String, Object> response = new HashMap<>();
        response.put("id", business.getId());
        response.put("name", business.getName());
        response.put("nameShort", business.getNameShort());
        response.put("ruc", business.getRuc());
        response.put("email", business.getEmail());
        response.put("phone", business.getPhone());
        response.put("secondaryPhone", business.getSecondaryPhone());
        response.put("address", business.getAddress());
        response.put("website", business.getWebsite());
        response.put("description", business.getDescription());
        response.put("commercialActivity", business.getCommercialActivity());
        response.put("tradeName", business.getTradeName());
        response.put("legalRepresentative", business.getLegalRepresentative());
        response.put("logo", business.getLogo());
        response.put("birthdayGreetingEnabled", Boolean.TRUE.equals(business.getBirthdayGreetingEnabled()));
        response.put("birthdayGreetingMessage", business.getBirthdayGreetingMessage());
        response.put("birthdayGreetingShowPhoto", business.getBirthdayGreetingShowPhoto() == null
                || Boolean.TRUE.equals(business.getBirthdayGreetingShowPhoto()));
        response.put("active", business.isActive());
        response.put("registrationDate", business.getRegistrationDate());
        response.put("createdAt", business.getCreatedAt());
        response.put("updatedAt", business.getUpdatedAt());
        // Contactos de emergencia (JSON plano)
        response.put("emergencyContacts", business.getEmergencyContacts());
        
        // Incluir relaciones mapeadas a DTOs ligeros para evitar proxys/lazy en JSON
        java.util.function.Function<com.improvementsolutions.model.Department, Map<String, Object>> deptDto = d -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", d.getId());
            m.put("name", d.getName());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.Position, Map<String, Object>> posDto = p -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", p.getId());
            m.put("name", p.getName());
            if (p.getDepartment() != null) m.put("departmentId", p.getDepartment().getId());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.TypeDocument, Map<String, Object>> tdDto = t -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", t.getId());
            m.put("name", t.getName());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.TypeContract, Map<String, Object>> tcDto = t -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", t.getId());
            m.put("name", t.getName());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.CourseCertification, Map<String, Object>> ccDto = c -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", c.getId());
            m.put("name", c.getName());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.CardCatalog, Map<String, Object>> cardDto = c -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", c.getId());
            m.put("name", c.getName());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.WorkSchedule, Map<String, Object>> wsDto = w -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", w.getId());
            m.put("name", w.getName());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.WorkShift, Map<String, Object>> wshDto = w -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", w.getId());
            m.put("name", w.getName());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.Iess, Map<String, Object>> iessDto = i -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", i.getId());
            // Mantener compatibilidad: frontend puede usar 'code' o 'name'
            m.put("code", i.getCode());
            m.put("name", i.getCode());
            return m;
        };

        response.put("departments", business.getDepartments().stream().map(deptDto).collect(Collectors.toList()));
        response.put("positions", business.getPositions().stream().map(posDto).collect(Collectors.toList()));
        response.put("type_documents", business.getTypeDocuments().stream().map(tdDto).collect(Collectors.toList()));
        response.put("type_contracts", business.getTypeContracts().stream().map(tcDto).collect(Collectors.toList()));
        response.put("course_certifications", business.getCourseCertifications().stream().map(ccDto).collect(Collectors.toList()));
        response.put("cards", business.getCards().stream().map(cardDto).collect(Collectors.toList()));
        response.put("workSchedules", business.getWorkSchedules().stream().map(wsDto).collect(Collectors.toList()));
        response.put("workShifts", business.getWorkShifts().stream().map(wshDto).collect(Collectors.toList()));
        response.put("bloodTypes", business.getBloodTypes().stream().map(item -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", item.getId());
            m.put("name", item.getName());
            return m;
        }).collect(Collectors.toList()));
        response.put("ieses", business.getIessItems().stream().map(iessDto).collect(Collectors.toList()));
        
        // Mantenimiento: Tipos de Vehículo y Estados de Unidad
        java.util.function.Function<com.improvementsolutions.model.TipoVehiculo, Map<String, Object>> tvDto = tv -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", tv.getId());
            m.put("name", tv.getName());
            m.put("description", tv.getDescription());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.EstadoUnidad, Map<String, Object>> euDto = eu -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", eu.getId());
            m.put("name", eu.getName());
            m.put("description", eu.getDescription());
            return m;
        };
        response.put("tipoVehiculos", business.getTipoVehiculos().stream().map(tvDto).collect(Collectors.toList()));
        response.put("estadoUnidades", business.getEstadoUnidades().stream().map(euDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.MarcaVehiculo, Map<String, Object>> simpleDto =
            e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; };
        response.put("marcaVehiculos", business.getMarcaVehiculos().stream().map(simpleDto).collect(Collectors.toList()));
        java.util.function.Function<com.improvementsolutions.model.ClaseVehiculo, Map<String, Object>> claseDto =
            e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; };
        response.put("claseVehiculos", business.getClaseVehiculos().stream().map(claseDto).collect(Collectors.toList()));
        java.util.function.Function<com.improvementsolutions.model.EntidadRemitente, Map<String, Object>> erDto =
            e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); m.put("category", e.getCategoryOrDefault()); return m; };
        response.put("entidadRemitentes", businessService.listEntidadRemitentesByBusinessId(business.getId()).stream().map(erDto).collect(Collectors.toList()));
        response.put("tipoCombustibles", business.getTipoCombustibles().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("colorVehiculos", business.getColorVehiculos().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("transmisiones", business.getTransmisiones().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("propietarioVehiculos", business.getPropietarioVehiculos().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("unidadMedidas", business.getUnidadMedidas().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("ubicacionRutas", business.getUbicacionRutas().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("paisOrigenes", business.getPaisOrigenes().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("numeroEjes", business.getNumeroEjes().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));
        response.put("configuracionEjes", business.getConfiguracionEjes().stream().map(e -> { Map<String, Object> m = new HashMap<>(); m.put("id", e.getId()); m.put("name", e.getName()); m.put("description", e.getDescription()); return m; }).collect(Collectors.toList()));

        // === Gerencia de Viajes === (metodología + niveles como en /api/public/* para filtrar en el front)
        java.util.function.Function<Object, Map<String, Object>> viajesDto = this::toGerenciaViajeCatalogItemDto;
        response.put("distanciaRecorrers", business.getDistanciaRecorrers().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("tipoVias", business.getTipoVias().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("condicionClimaticas", business.getCondicionClimaticas().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("horarioCirculaciones", business.getHorarioCirculaciones().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("estadoCarreteras", business.getEstadoCarreteras().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("tipoCargas", business.getTipoCargas().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("horaConducciones", business.getHoraConducciones().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("horaDescansos", business.getHoraDescansos().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("medioComunicaciones", business.getMedioComunicaciones().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("transportaPasajeros", business.getTransportaPasajeros().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("metodologiaRiesgos", business.getMetodologiaRiesgos().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("posiblesRiesgosVia", business.getPosiblesRiesgosVia().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("otrosPeligrosViajeCatalogo", business.getOtrosPeligrosViajeCatalogo().stream().map(viajesDto).collect(Collectors.toList()));
        response.put("medidasControlTomadasViajeCatalogo", business.getMedidasControlTomadasViajeCatalogo().stream().map(viajesDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.Iso9001CatalogItem, Map<String, Object>> iso9001Dto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("code", it.getCode());
            m.put("description", it.getDescription());
            m.put("catalogCode", it.getCatalogCode());
            return m;
        };
        response.put("iso9001CatalogItems", business.getIso9001CatalogItems().stream().map(iso9001Dto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.EppFamily, Map<String, Object>> eppFamilyDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("code", it.getCode());
            m.put("description", it.getDescription());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.EppSection, Map<String, Object>> eppSectionDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("code", it.getCode());
            m.put("description", it.getDescription());
            if (it.getFamily() != null) {
                m.put("familyId", it.getFamily().getId());
                m.put("familyCode", it.getFamily().getCode());
                m.put("familyName", it.getFamily().getName());
            }
            return m;
        };
        response.put("eppFamilies", business.getEppFamilies().stream().map(eppFamilyDto).collect(Collectors.toList()));
        response.put("eppSections", business.getEppSections().stream().map(eppSectionDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryEntryType, Map<String, Object>> entryTypeDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryEntryTypes", business.getInventoryEntryTypes().stream().map(entryTypeDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryOutputType, Map<String, Object>> outputTypeDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryOutputTypes", business.getInventoryOutputTypes().stream().map(outputTypeDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryAcontecimientoType, Map<String, Object>> acontecimientoDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryAcontecimientoTypes", business.getInventoryAcontecimientoTypes().stream().map(acontecimientoDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryEstadoEpi, Map<String, Object>> estadoEpiDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryEstadoEpis", business.getInventoryEstadoEpis().stream().map(estadoEpiDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.inventory.InventorySupplierGlobal, Map<String, Object>> invSupDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("ruc", it.getRuc());
            m.put("phone", it.getPhone());
            m.put("email", it.getEmail());
            m.put("address", it.getAddress());
            return m;
        };
        response.put("inventorySupplierGlobals", business.getInventorySupplierGlobals().stream().map(invSupDto).collect(Collectors.toList()));

        // Configuración de mantenimiento (JSON plano almacenado en la entidad)
        response.put("maintenanceConfig", business.getMaintenanceConfig());
        // Contactos de emergencia (JSON plano almacenado en la entidad)
        response.put("emergencyContacts", business.getEmergencyContacts());
        // Filtrar duplicados: solo una relación activa por matriz de obligación (por catalog id)
        java.util.Map<Long, com.improvementsolutions.model.BusinessObligationMatrix> obligationMap = new java.util.LinkedHashMap<>();
        for (com.improvementsolutions.model.BusinessObligationMatrix bom : business.getBusinessObligationMatrices()) {
            if (bom.getObligationMatrix() == null) continue;
            Long catId = bom.getObligationMatrix().getId();
            // Conservar la primera aparición
            if (!obligationMap.containsKey(catId)) {
                obligationMap.put(catId, bom);
            }
        }
        // Mapear obligación por empresa a estructura ligera
        List<Map<String, Object>> bomDtos = new ArrayList<>();
        for (com.improvementsolutions.model.BusinessObligationMatrix bom : obligationMap.values()) {
            if (bom == null) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("id", bom.getId());
            m.put("name", bom.getName());
            m.put("description", bom.getDescription());
            m.put("observations", bom.getObservations());
            m.put("priority", bom.getPriority());
            m.put("status", bom.getStatus());
            m.put("dueDate", bom.getDueDate());
            m.put("createdAt", bom.getCreatedAt());
            m.put("updatedAt", bom.getUpdatedAt());
            m.put("completed", bom.isCompleted());
            m.put("completionDate", bom.getCompletionDate());
            m.put("currentVersion", bom.getCurrentVersion());
            if (bom.getObligationMatrix() != null) {
                Map<String, Object> cat = new HashMap<>();
                cat.put("id", bom.getObligationMatrix().getId());
                cat.put("name", bom.getObligationMatrix().getName());
                cat.put("legalRegulation", bom.getObligationMatrix().getLegalRegulation());
                cat.put("description", bom.getObligationMatrix().getDescription());
                m.put("obligationMatrix", cat);
            }
            bomDtos.add(m);
        }
        response.put("obligation_matrices", bomDtos);

        // Usuarios (solo info básica + roles por nombre)
        List<Map<String, Object>> userDtos = new ArrayList<>();
        for (com.improvementsolutions.model.User u : business.getUsers()) {
            if (u == null) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("id", u.getId());
            m.put("username", u.getUsername());
            m.put("name", u.getName());
            m.put("email", u.getEmail());
            m.put("active", u.getActive());
            // Roles por nombre si están inicializados
            List<String> roleNames = new ArrayList<>();
            try {
                for (com.improvementsolutions.model.Role r : u.getRoles()) {
                    if (r != null && r.getName() != null) roleNames.add(r.getName());
                }
            } catch (Exception ignored) {}
            m.put("roles", roleNames);
            userDtos.add(m);
        }
        response.put("users", userDtos);

        // Empresas contratistas y bloques (ligeros)
        List<Map<String, Object>> ccDtos = new ArrayList<>();
        for (com.improvementsolutions.model.ContractorCompany c : business.getContractorCompanies()) {
            if (c == null) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("id", c.getId());
            m.put("name", c.getName());
            ccDtos.add(m);
        }
        response.put("contractor_companies", ccDtos);

        List<Map<String, Object>> cbDtos = new ArrayList<>();
        for (com.improvementsolutions.model.ContractorBlock b : business.getContractorBlocks()) {
            if (b == null) continue;
            Map<String, Object> m = new HashMap<>();
            m.put("id", b.getId());
            try { m.put("name", b.getName()); } catch (Exception ignored) {}
            if (b.getContractorCompany() != null) {
                Map<String, Object> cc = new HashMap<>();
                cc.put("id", b.getContractorCompany().getId());
                cc.put("name", b.getContractorCompany().getName());
                m.put("contractorCompany", cc);
            }
            cbDtos.add(m);
        }
        response.put("contractor_blocks", cbDtos);
        
        // Mantener compatibilidad hacia atrás
        if (!business.getContractorCompanies().isEmpty()) {
            com.improvementsolutions.model.ContractorCompany c = business.getContractorCompanies().get(0);
            Map<String, Object> cc = new HashMap<>();
            cc.put("id", c.getId());
            cc.put("name", c.getName());
            response.put("contractor_company", cc);
        } else {
            response.put("contractor_company", null);
        }
        
        return ResponseEntity.ok(response);
    }

    // Detalles para operación (Admin, Supervisor, Gestor): contratistas, bloques y catálogos de viajes
    @GetMapping("/{id}/details")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'USER', 'MANAGER')")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> getBusinessDetails(@PathVariable Long id) {
        Business business = businessService.findByIdWithAllRelations(id)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        Map<String, Object> response = new HashMap<>();
        response.put("id", business.getId());
        response.put("name", business.getName());
        response.put("nameShort", business.getNameShort());
        response.put("ruc", business.getRuc());
        response.put("email", business.getEmail());
        response.put("phone", business.getPhone());
        response.put("secondaryPhone", business.getSecondaryPhone());
        response.put("address", business.getAddress());
        response.put("website", business.getWebsite());
        response.put("description", business.getDescription());
        response.put("commercialActivity", business.getCommercialActivity());
        response.put("tradeName", business.getTradeName());
        response.put("legalRepresentative", business.getLegalRepresentative());
        response.put("logo", business.getLogo());
        response.put("birthdayGreetingEnabled", Boolean.TRUE.equals(business.getBirthdayGreetingEnabled()));
        response.put("birthdayGreetingMessage", business.getBirthdayGreetingMessage());
        response.put("birthdayGreetingShowPhoto", business.getBirthdayGreetingShowPhoto() == null
                || Boolean.TRUE.equals(business.getBirthdayGreetingShowPhoto()));
        response.put("active", business.isActive());
        response.put("registrationDate", business.getRegistrationDate());
        response.put("createdAt", business.getCreatedAt());
        response.put("updatedAt", business.getUpdatedAt());
        response.put("emergencyContacts", business.getEmergencyContacts());

        // Mapear relaciones a DTOs ligeros para evitar problemas de serialización LAZY
        List<Map<String, Object>> contractorCompaniesDto = new ArrayList<>();
        if (business.getContractorCompanies() != null) {
            for (ContractorCompany cc : business.getContractorCompanies()) {
                if (cc == null) continue;
                Map<String, Object> m = new HashMap<>();
                m.put("id", cc.getId());
                m.put("name", cc.getName());
                m.put("code", cc.getCode());
                m.put("active", cc.getActive());
                contractorCompaniesDto.add(m);
            }
        }

        List<Map<String, Object>> contractorBlocksDto = new ArrayList<>();
        if (business.getContractorBlocks() != null) {
            for (ContractorBlock cb : business.getContractorBlocks()) {
                if (cb == null) continue;
                Map<String, Object> m = new HashMap<>();
                m.put("id", cb.getId());
                m.put("name", cb.getName());
                m.put("code", cb.getCode());
                m.put("active", cb.getActive());
                ContractorCompany cc = cb.getContractorCompany();
                if (cc != null) {
                    m.put("contractorCompanyId", cc.getId());
                    m.put("contractorCompanyName", cc.getName());
                } else {
                    m.put("contractorCompanyId", null);
                    m.put("contractorCompanyName", null);
                }
                contractorBlocksDto.add(m);
            }
        }

        response.put("contractor_companies", contractorCompaniesDto);
        response.put("contractor_blocks", contractorBlocksDto);

        // Compatibilidad hacia atrás: contractor_company singular
        if (!contractorCompaniesDto.isEmpty()) {
            response.put("contractor_company", contractorCompaniesDto.get(0));
        } else {
            response.put("contractor_company", null);
        }

        // Gerencia de viajes: catálogos por empresa (misma forma que GET /{id}/admin) para formularios operativos.
        java.util.function.Function<Object, Map<String, Object>> viajesDetailsDto = this::toGerenciaViajeCatalogItemDto;
        response.put("distanciaRecorrers", safeStream(business.getDistanciaRecorrers()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("tipoVias", safeStream(business.getTipoVias()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("condicionClimaticas", safeStream(business.getCondicionClimaticas()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("horarioCirculaciones", safeStream(business.getHorarioCirculaciones()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("estadoCarreteras", safeStream(business.getEstadoCarreteras()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("tipoCargas", safeStream(business.getTipoCargas()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("horaConducciones", safeStream(business.getHoraConducciones()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("horaDescansos", safeStream(business.getHoraDescansos()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("medioComunicaciones", safeStream(business.getMedioComunicaciones()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("transportaPasajeros", safeStream(business.getTransportaPasajeros()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("metodologiaRiesgos", safeStream(business.getMetodologiaRiesgos()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("posiblesRiesgosVia", safeStream(business.getPosiblesRiesgosVia()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("otrosPeligrosViajeCatalogo", safeStream(business.getOtrosPeligrosViajeCatalogo()).map(viajesDetailsDto).collect(Collectors.toList()));
        response.put("medidasControlTomadasViajeCatalogo", safeStream(business.getMedidasControlTomadasViajeCatalogo()).map(viajesDetailsDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.Iso9001CatalogItem, Map<String, Object>> iso9001DetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("code", it.getCode());
            m.put("description", it.getDescription());
            m.put("catalogCode", it.getCatalogCode());
            return m;
        };
        response.put("iso9001CatalogItems", safeStream(business.getIso9001CatalogItems()).map(iso9001DetailsDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.EppFamily, Map<String, Object>> eppFamilyDetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("code", it.getCode());
            m.put("description", it.getDescription());
            return m;
        };
        java.util.function.Function<com.improvementsolutions.model.EppSection, Map<String, Object>> eppSectionDetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("code", it.getCode());
            m.put("description", it.getDescription());
            if (it.getFamily() != null) {
                m.put("familyId", it.getFamily().getId());
                m.put("familyCode", it.getFamily().getCode());
                m.put("familyName", it.getFamily().getName());
            }
            return m;
        };
        response.put("eppFamilies", safeStream(business.getEppFamilies()).map(eppFamilyDetailsDto).collect(Collectors.toList()));
        response.put("eppSections", safeStream(business.getEppSections()).map(eppSectionDetailsDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryEntryType, Map<String, Object>> entryTypeDetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryEntryTypes", safeStream(business.getInventoryEntryTypes()).map(entryTypeDetailsDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryOutputType, Map<String, Object>> outputTypeDetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryOutputTypes", safeStream(business.getInventoryOutputTypes()).map(outputTypeDetailsDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryAcontecimientoType, Map<String, Object>> acontecimientoDetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryAcontecimientoTypes", safeStream(business.getInventoryAcontecimientoTypes()).map(acontecimientoDetailsDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.InventoryEstadoEpi, Map<String, Object>> estadoEpiDetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("description", it.getDescription());
            return m;
        };
        response.put("inventoryEstadoEpis", safeStream(business.getInventoryEstadoEpis()).map(estadoEpiDetailsDto).collect(Collectors.toList()));

        java.util.function.Function<com.improvementsolutions.model.inventory.InventorySupplierGlobal, Map<String, Object>> invSupDetailsDto = it -> {
            Map<String, Object> m = new HashMap<>();
            m.put("id", it.getId());
            m.put("name", it.getName());
            m.put("ruc", it.getRuc());
            m.put("phone", it.getPhone());
            m.put("email", it.getEmail());
            m.put("address", it.getAddress());
            return m;
        };
        response.put("inventorySupplierGlobals", safeStream(business.getInventorySupplierGlobals()).map(invSupDetailsDto).collect(Collectors.toList()));

        log.debug("[BusinessController] getBusinessDetails id={} companies={} blocks={}", id,
                contractorCompaniesDto.size(), contractorBlocksDto.size());

        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA CURSOS Y CERTIFICACIONES ===
    @PostMapping("/{businessId}/course-certifications/{courseCertificationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addCourseCertificationToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long courseCertificationId) {

        businessService.addCourseCertificationToBusiness(businessId, courseCertificationId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Curso/Certificación agregado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/course-certifications/{courseCertificationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeCourseCertificationFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long courseCertificationId) {

        businessService.removeCourseCertificationFromBusiness(businessId, courseCertificationId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Curso/Certificación eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA TARJETAS ===
    @PostMapping("/{businessId}/cards/{cardId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addCardToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long cardId) {

        businessService.addCardToBusiness(businessId, cardId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tarjeta agregada exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/cards/{cardId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeCardFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long cardId) {

        businessService.removeCardFromBusiness(businessId, cardId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tarjeta eliminada exitosamente");
        return ResponseEntity.ok(response);
    }

    @PutMapping("/{id}/admin/configurations")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Transactional
    public ResponseEntity<Business> updateBusinessAdminConfigurations(
            @PathVariable Long id,
            @RequestBody Map<String, Object> configurations) {
        
        try {
            Business business = businessService.findByIdWithAllRelations(id)
                    .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
            
            System.out.println("=== DEBUG CONFIGURACIONES ===");
            System.out.println("ID de empresa: " + id);
            System.out.println("Configuraciones recibidas: " + configurations);
            
            // Actualizar IESS si están presentes
            if (configurations.containsKey("iessItems")) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> iessItemsData = (List<Map<String, Object>>) configurations.get("iessItems");
                
                System.out.println("Datos IESS recibidos: " + iessItemsData);
                
                // Limpiar relaciones IESS actuales de forma segura en el lado propietario
                // Evita tocar el lado inverso LAZY (iess.businesses) que puede causar LazyInitializationException
                business.getIessItems().clear();

                // Agregar los nuevos IESS usando helper para relación bidireccional
                for (Map<String, Object> iessData : iessItemsData) {
                    Object rawId = iessData.get("id");
                    if (rawId == null) {
                        System.err.println("IESS sin 'id' en payload: " + iessData);
                        continue;
                    }
                    Long iessId = Long.valueOf(rawId.toString());
                    System.out.println("Buscando IESS con ID: " + iessId);
                    
                    Optional<Iess> iessOptional = iessRepository.findById(iessId);
                    if (iessOptional.isPresent()) {
                        Iess iess = iessOptional.get();
                        business.addIessItem(iess);
                        System.out.println("IESS agregado: " + iess.getDescription());
                    } else {
                        System.err.println("IESS no encontrado con ID: " + iessId);
                    }
                }
                
                System.out.println("Total IESS asignados: " + business.getIessItems().size());
            }

            // Actualizar empresas contratistas si está presente
            if (configurations.containsKey("contractorCompanies")) {
                Object contractorCompaniesData = configurations.get("contractorCompanies");
                
                // Limpiar empresas contratistas actuales
                business.setContractorCompanies(new ArrayList<>());
                
                if (contractorCompaniesData != null) {
                    @SuppressWarnings("unchecked")
                    List<Map<String, Object>> companiesDataList = (List<Map<String, Object>>) contractorCompaniesData;
                    
                    System.out.println("Datos empresas contratistas recibidos: " + companiesDataList);
                    
                    // Agregar las nuevas empresas contratistas
                    for (Map<String, Object> companyData : companiesDataList) {
                        Long contractorCompanyId = Long.valueOf(companyData.get("id").toString());
                        
                        System.out.println("Buscando empresa contratista con ID: " + contractorCompanyId);
                        
                        Optional<ContractorCompany> contractorCompanyOptional = contractorCompanyRepository.findById(contractorCompanyId);
                        if (contractorCompanyOptional.isPresent()) {
                            ContractorCompany contractorCompany = contractorCompanyOptional.get();
                            business.getContractorCompanies().add(contractorCompany);
                            System.out.println("Empresa contratista asignada: " + contractorCompany.getName());
                        } else {
                            System.err.println("Empresa contratista no encontrada con ID: " + contractorCompanyId);
                        }
                    }
                }
                
                System.out.println("Total empresas contratistas asignadas: " + business.getContractorCompanies().size());
            }
            
            // Mantener compatibilidad hacia atrás con contractorCompany (singular)
            if (configurations.containsKey("contractorCompany")) {
                Object contractorCompanyData = configurations.get("contractorCompany");
                
                if (contractorCompanyData == null) {
                    // Remover todas las empresas contratistas
                    business.setContractorCompanies(new ArrayList<>());
                    business.setContractorBlocks(new ArrayList<>());
                    System.out.println("Todas las empresas contratistas removidas");
                } else {
                    @SuppressWarnings("unchecked")
                    Map<String, Object> companyData = (Map<String, Object>) contractorCompanyData;
                    Long contractorCompanyId = Long.valueOf(companyData.get("id").toString());
                    
                    System.out.println("Buscando empresa contratista con ID: " + contractorCompanyId);
                    
                    Optional<ContractorCompany> contractorCompanyOptional = contractorCompanyRepository.findById(contractorCompanyId);
                    if (contractorCompanyOptional.isPresent()) {
                        ContractorCompany contractorCompany = contractorCompanyOptional.get();
                        // Para compatibilidad, reemplazar todas las empresas contratistas con esta una
                        business.setContractorCompanies(new ArrayList<>());
                        business.getContractorCompanies().add(contractorCompany);
                        System.out.println("Empresa contratista asignada (modo singular): " + contractorCompany.getName());
                    } else {
                        System.err.println("Empresa contratista no encontrada con ID: " + contractorCompanyId);
                    }
                }
            }

            // Actualizar bloques contratistas si están presentes
            if (configurations.containsKey("contractorBlocks")) {
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> contractorBlocksData = (List<Map<String, Object>>) configurations.get("contractorBlocks");
                
                System.out.println("Datos bloques contratistas recibidos: " + contractorBlocksData);
                
                // Limpiar los bloques actuales
                business.setContractorBlocks(new ArrayList<>());
                
                // Agregar los nuevos bloques
                for (Map<String, Object> blockData : contractorBlocksData) {
                    Long blockId = Long.valueOf(blockData.get("id").toString());
                    System.out.println("Buscando bloque contratista con ID: " + blockId);
                    
                    Optional<ContractorBlock> blockOptional = contractorBlockRepository.findById(blockId);
                    if (blockOptional.isPresent()) {
                        ContractorBlock block = blockOptional.get();
                        business.getContractorBlocks().add(block);
                        System.out.println("Bloque contratista agregado: " + block.getName());
                    } else {
                        System.err.println("Bloque contratista no encontrado con ID: " + blockId);
                    }
                }
                
                System.out.println("Total bloques contratistas asignados: " + business.getContractorBlocks().size());
            }
            
            // Actualizar el timestamp
            business.setUpdatedAt(LocalDateTime.now());
            
            // USAR businessRepository.save() en lugar de businessService.update()
            // porque save() maneja las relaciones ManyToMany correctamente
            Business updatedBusiness = businessRepository.save(business);
            
            System.out.println("Empresa actualizada exitosamente con " + updatedBusiness.getIessItems().size() + " IESS");
            
            return ResponseEntity.ok(updatedBusiness);
            
        } catch (Exception e) {
            System.err.println("Error en updateBusinessAdminConfigurations: " + e.getMessage());
            e.printStackTrace();
            throw new RuntimeException("Error al procesar las configuraciones: " + e.getMessage());
        }
    }

    @GetMapping("/byUser/{userId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'USER', 'MANAGER')")
    public ResponseEntity<List<Business>> getBusinessesByUserId(@PathVariable Long userId) {
        List<Business> businesses = businessService.findByUserId(userId);
        return ResponseEntity.ok(businesses);
    }

    @PostMapping
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<?> createBusiness(@RequestBody Business business) {
        try {
            Business createdBusiness = businessService.create(business);
            return new ResponseEntity<>(createdBusiness, HttpStatus.CREATED);
        } catch (DataIntegrityViolationException dive) {
            String raw = dive.getMostSpecificCause() != null
                    ? dive.getMostSpecificCause().getMessage()
                    : dive.getMessage();
            log.error("[BusinessController] Violación de integridad al crear empresa: {}", raw);
            String message = "No se pudo guardar la empresa. Revise que el RUC no esté repetido.";
            if (raw != null && raw.toLowerCase().contains("value too long")) {
                message = "Un texto supera el límite del registro. Acorte la dirección, la descripción o la razón social.";
            } else if (raw != null && raw.toLowerCase().contains("ruc")) {
                message = "Ese RUC ya está registrado.";
            }
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new com.improvementsolutions.dto.ErrorResponse(message, "CONFLICT", 409));
        } catch (IllegalArgumentException iae) {
            log.warn("[BusinessController] Datos inválidos al crear empresa: {}", iae.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new com.improvementsolutions.dto.ErrorResponse(iae.getMessage(), "BAD_REQUEST", 400));
        } catch (RuntimeException re) {
            log.warn("[BusinessController] Error de validación al crear empresa: {}", re.getMessage());
            // Nuestras validaciones en servicio lanzan RuntimeException con mensajes claros
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new com.improvementsolutions.dto.ErrorResponse(re.getMessage(), "BAD_REQUEST", 400));
        } catch (Exception e) {
            log.error("[BusinessController] Error inesperado al crear empresa: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new com.improvementsolutions.dto.ErrorResponse(
                            "Error interno al crear empresa",
                            "INTERNAL_SERVER_ERROR",
                            500));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<?> updateBusiness(@PathVariable Long id, @RequestBody Business business) {
        try {
            Business updatedBusiness = businessService.update(id, business);
            return ResponseEntity.ok(updatedBusiness);
        } catch (DataIntegrityViolationException dive) {
            log.error("[BusinessController] Violación de integridad al actualizar empresa {}: {}", id, dive.getMessage());
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(new com.improvementsolutions.dto.ErrorResponse(
                            "Conflicto de datos (posible RUC duplicado)",
                            "CONFLICT",
                            409));
        } catch (IllegalArgumentException iae) {
            log.warn("[BusinessController] Datos inválidos al actualizar empresa {}: {}", id, iae.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new com.improvementsolutions.dto.ErrorResponse(iae.getMessage(), "BAD_REQUEST", 400));
        } catch (RuntimeException re) {
            log.warn("[BusinessController] Error de validación al actualizar empresa {}: {}", id, re.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                    .body(new com.improvementsolutions.dto.ErrorResponse(re.getMessage(), "BAD_REQUEST", 400));
        } catch (Exception e) {
            log.error("[BusinessController] Error inesperado al actualizar empresa {}: {}", id, e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(new com.improvementsolutions.dto.ErrorResponse(
                            "Error interno al actualizar empresa",
                            "INTERNAL_SERVER_ERROR",
                            500));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Void> deleteBusiness(@PathVariable Long id) {
        businessService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/ruc/{ruc}")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ResponseEntity<Void> deleteBusinessByRuc(@PathVariable String ruc) {
        Business business = businessService.findByRuc(ruc)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada con RUC: " + ruc));
        businessService.delete(business.getId());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{businessId}/users/{userId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> addUserToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long userId,
            Authentication authentication) {
        try {
            userAdminAuthorizationService.assertCanAccessBusiness(authentication, businessId);
            User target = userService.findByIdWithRoles(userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
            // No asociar Superadmins desde Admin empresa; Super puede asociar admin/user
            if (userAdminAuthorizationService.isCompanyAdmin(authentication)
                    && UserAdminAuthorizationService.hasRole(target, UserAdminAuthorizationService.ROLE_SUPER_ADMIN)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes asociar Superadministradores");
            }
            if (userAdminAuthorizationService.isCompanyAdmin(authentication)
                    && UserAdminAuthorizationService.hasRole(target, UserAdminAuthorizationService.ROLE_ADMIN)) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes asociar administradores de empresa");
            }
            businessService.addUserToBusiness(businessId, userId);
            return ResponseEntity.ok().build();
        } catch (ResponseStatusException rse) {
            return ResponseEntity.status(rse.getStatusCode())
                    .body(Map.of("message", rse.getReason() != null ? rse.getReason() : "Forbidden"));
        }
    }

    @PostMapping("/ruc/{ruc}/users/{userId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> addUserToBusinessByRuc(
            @PathVariable String ruc,
            @PathVariable Long userId,
            Authentication authentication) {
        try {
            Business business = businessService.findByRuc(ruc)
                    .orElseThrow(() -> new RuntimeException("Empresa no encontrada con RUC: " + ruc));
            userAdminAuthorizationService.assertCanAccessBusiness(authentication, business.getId());
            User target = userService.findByIdWithRoles(userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
            if (userAdminAuthorizationService.isCompanyAdmin(authentication)
                    && (UserAdminAuthorizationService.hasRole(target, UserAdminAuthorizationService.ROLE_SUPER_ADMIN)
                    || UserAdminAuthorizationService.hasRole(target, UserAdminAuthorizationService.ROLE_ADMIN))) {
                throw new ResponseStatusException(HttpStatus.FORBIDDEN, "No puedes asociar este tipo de usuario");
            }
            businessService.addUserToBusiness(business.getId(), userId);
            return ResponseEntity.ok().build();
        } catch (ResponseStatusException rse) {
            return ResponseEntity.status(rse.getStatusCode())
                    .body(Map.of("message", rse.getReason() != null ? rse.getReason() : "Forbidden"));
        }
    }

    @GetMapping("/{businessId}/users")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> getUsersByBusiness(@PathVariable Long businessId,
                                                Authentication authentication) {
        try {
            userAdminAuthorizationService.assertCanAccessBusiness(authentication, businessId);
            // En producción spring.jpa.open-in-view está deshabilitado, por lo que
            // acceder a colecciones LAZY fuera de una transacción causa LazyInitializationException.
            // Usamos el método transaccional que inicializa todas las relaciones necesarias.
            Business business = businessService.findByIdWithAllRelations(businessId)
                    .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
            List<User> users = new ArrayList<>(business.getUsers() != null ? business.getUsers() : List.of());
            users = userAdminAuthorizationService.filterVisibleUsers(authentication, users);
            return ResponseEntity.ok(UserResponseDto.fromUsers(users));
        } catch (ResponseStatusException rse) {
            return ResponseEntity.status(rse.getStatusCode())
                    .body(Map.of("message", rse.getReason() != null ? rse.getReason() : "Forbidden"));
        }
    }

    @GetMapping("/available-users")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> getAvailableUsers(Authentication authentication) {
        try {
            List<User> users = businessService.getAllUsers();
            users = userAdminAuthorizationService.filterVisibleUsers(authentication, users);
            return ResponseEntity.ok(users);
        } catch (ResponseStatusException rse) {
            return ResponseEntity.status(rse.getStatusCode())
                    .body(Map.of("message", rse.getReason() != null ? rse.getReason() : "Forbidden"));
        }
    }

    @DeleteMapping("/{businessId}/users/{userId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> removeUserFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long userId,
            Authentication authentication) {
        try {
            userAdminAuthorizationService.assertCanAccessBusiness(authentication, businessId);
            User target = userService.findByIdWithRoles(userId)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado"));
            userAdminAuthorizationService.assertCanMutateUser(authentication, target);
            businessService.removeUserFromBusiness(businessId, userId);
            return ResponseEntity.ok().build();
        } catch (ResponseStatusException rse) {
            return ResponseEntity.status(rse.getStatusCode())
                    .body(Map.of("message", rse.getReason() != null ? rse.getReason() : "Forbidden"));
        }
    }

    // Endpoints públicos
    @GetMapping("/public/search")
    public ResponseEntity<List<Business>> searchBusinessesByName(@RequestParam String name) {
        List<Business> businesses = businessService.findByName(name);
        return ResponseEntity.ok(businesses);
    }

    @GetMapping("/public/ruc/{ruc}")
    public ResponseEntity<BusinessListDto> getBusinessByRuc(@PathVariable String ruc) {
        return businessService.findByRuc(ruc)
                .map(b -> ResponseEntity.ok(BusinessListDto.fromEntity(b)))
                .orElse(ResponseEntity.notFound().build());
    }

    // === ENDPOINTS PARA DEPARTAMENTOS ===
    @PostMapping("/{businessId}/departments/{departmentId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addDepartmentToBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long departmentId) {
        
        businessService.addDepartmentToBusiness(businessId, departmentId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Departamento agregado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/departments/{departmentId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeDepartmentFromBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long departmentId) {
        
        businessService.removeDepartmentFromBusiness(businessId, departmentId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Departamento eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA CARGOS ===
    @PostMapping("/{businessId}/positions/{positionId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addPositionToBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long positionId) {
        
        businessService.addPositionToBusiness(businessId, positionId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Cargo agregado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/positions/{positionId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removePositionFromBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long positionId) {
        
        businessService.removePositionFromBusiness(businessId, positionId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Cargo eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA TIPOS DE DOCUMENTO ===
    @PostMapping("/{businessId}/type-documents/{typeDocumentId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTypeDocumentToBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long typeDocumentId) {
        
        businessService.addTypeDocumentToBusiness(businessId, typeDocumentId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de documento agregado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/type-documents/{typeDocumentId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTypeDocumentFromBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long typeDocumentId) {
        
        businessService.removeTypeDocumentFromBusiness(businessId, typeDocumentId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de documento eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA TIPOS DE CONTRATO ===
    @PostMapping("/{businessId}/type-contracts/{typeContractId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTypeContractToBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long typeContractId) {
        
        businessService.addTypeContractToBusiness(businessId, typeContractId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de contrato agregado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/type-contracts/{typeContractId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTypeContractFromBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long typeContractId) {
        
        businessService.removeTypeContractFromBusiness(businessId, typeContractId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de contrato eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA MATRICES DE OBLIGACIONES ===
    @PostMapping("/{businessId}/obligation-matrices/{obligationMatrixId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addObligationMatrixToBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long obligationMatrixId) {
        
        businessService.addObligationMatrixToBusiness(businessId, obligationMatrixId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Matriz de obligación agregada exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/obligation-matrices/{obligationMatrixId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeObligationMatrixFromBusiness(
            @PathVariable Long businessId, 
            @PathVariable Long obligationMatrixId) {
        
        businessService.removeObligationMatrixFromBusiness(businessId, obligationMatrixId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Matriz de obligación eliminada exitosamente");
        return ResponseEntity.ok(response);
    }

    // Replicar matrices de obligaciones desde una empresa origen a múltiples empresas destino
    @PostMapping("/{sourceBusinessId}/obligation-matrices/replicate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> replicateObligationMatrices(
            @PathVariable Long sourceBusinessId,
            @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Object> rawIds = (List<Object>) body.get("targetBusinessIds");
        if (rawIds == null) {
            throw new RuntimeException("Debe enviar 'targetBusinessIds' en el cuerpo");
        }
        List<Long> targetIds = new java.util.ArrayList<>();
        for (Object o : rawIds) {
            if (o == null) continue;
            targetIds.add(Long.valueOf(o.toString()));
        }
        businessService.replicateObligationMatrices(sourceBusinessId, targetIds);
        Map<String, Object> response = new HashMap<>();
        response.put("message", "Matrices replicadas exitosamente");
        response.put("sourceBusinessId", sourceBusinessId);
        response.put("replicatedTo", targetIds);
        return ResponseEntity.ok(response);
    }

    // Agregar en bloque matrices de catálogo a una empresa
    @PostMapping("/{businessId}/obligation-matrices/bulk")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Business> addObligationMatricesBulk(
            @PathVariable Long businessId,
            @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Object> rawCatalogIds = (List<Object>) body.get("catalogIds");
        if (rawCatalogIds == null) {
            throw new RuntimeException("Debe enviar 'catalogIds' en el cuerpo");
        }
        List<Long> catalogIds = new java.util.ArrayList<>();
        for (Object o : rawCatalogIds) {
            if (o == null) continue;
            catalogIds.add(Long.valueOf(o.toString()));
        }

        Business updated = businessService.addObligationMatricesToBusinessBulk(businessId, catalogIds);
        return ResponseEntity.ok(updated);
    }

    // === ENDPOINTS PARA JORNADAS DE TRABAJO ===
    @PostMapping("/{businessId}/work-schedules/{workScheduleId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addWorkScheduleToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long workScheduleId) {
        businessService.addWorkScheduleToBusiness(businessId, workScheduleId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Jornada de trabajo agregada exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/work-schedules/{workScheduleId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeWorkScheduleFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long workScheduleId) {
        businessService.removeWorkScheduleFromBusiness(businessId, workScheduleId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Jornada de trabajo eliminada exitosamente");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{businessId}/blood-types/{bloodTypeId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addBloodTypeToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long bloodTypeId) {
        businessService.addBloodTypeToBusiness(businessId, bloodTypeId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de sangre agregado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/blood-types/{bloodTypeId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeBloodTypeFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long bloodTypeId) {
        businessService.removeBloodTypeFromBusiness(businessId, bloodTypeId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de sangre quitado de la empresa");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA HORARIOS DE TRABAJO ===
    @PostMapping("/{businessId}/work-shifts/{workShiftId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addWorkShiftToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long workShiftId) {
        businessService.addWorkShiftToBusiness(businessId, workShiftId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Horario de trabajo agregado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/work-shifts/{workShiftId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeWorkShiftFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long workShiftId) {
        businessService.removeWorkShiftFromBusiness(businessId, workShiftId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Horario de trabajo eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS DE CONFIGURACIÓN DE MANTENIMIENTO (por empresa) ===
    @GetMapping("/{businessId}/maintenance-config")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<String> getMaintenanceConfig(@PathVariable Long businessId) {
        String json = businessService.getMaintenanceConfig(businessId);
        if (json == null || json.trim().isEmpty()) {
            json = "{}";
        }
        return ResponseEntity.ok(json);
    }

    @PutMapping("/{businessId}/maintenance-config")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<String> updateMaintenanceConfig(
            @PathVariable Long businessId,
            @RequestBody String maintenanceJson) {
        String saved = businessService.updateMaintenanceConfig(businessId, maintenanceJson);
        return ResponseEntity.ok(saved);
    }

    @GetMapping("/{businessId}/expiry-alerts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.expiry.ExpiryAlertConfigDto> getExpiryAlerts(
            @PathVariable Long businessId) {
        return ResponseEntity.ok(expiryNotificationService.getConfig(businessId));
    }

    @PutMapping("/{businessId}/expiry-alerts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.expiry.ExpiryAlertConfigDto> updateExpiryAlerts(
            @PathVariable Long businessId,
            @RequestBody com.improvementsolutions.dto.expiry.ExpiryAlertConfigDto body) {
        return ResponseEntity.ok(expiryNotificationService.saveConfig(businessId, body));
    }

    @GetMapping("/{businessId}/expiry-alerts/preview")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.expiry.ExpiryAlertPreviewDto> previewExpiryAlerts(
            @PathVariable Long businessId) {
        return ResponseEntity.ok(expiryNotificationService.preview(businessId));
    }

    @GetMapping("/{businessId}/expiry-alerts/inbox")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<com.improvementsolutions.dto.expiry.ExpiryAlertPreviewDto> inboxExpiryAlerts(
            @PathVariable Long businessId,
            Authentication authentication) {
        assertExpiryReader(authentication, businessId);
        return ResponseEntity.ok(expiryNotificationService.inbox(businessId));
    }

    @GetMapping("/{businessId}/expiry-alerts/inbox-talent")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<com.improvementsolutions.dto.expiry.ExpiryAlertPreviewDto> inboxTalentExpiryAlerts(
            @PathVariable Long businessId,
            Authentication authentication) {
        assertExpiryReader(authentication, businessId);
        return ResponseEntity.ok(expiryNotificationService.inboxTalent(businessId));
    }

    @PostMapping("/{businessId}/expiry-alerts/test")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.expiry.ExpiryAlertPreviewDto> testExpiryAlerts(
            @PathVariable Long businessId) {
        return ResponseEntity.ok(expiryNotificationService.sendTest(businessId));
    }

    @PostMapping("/{businessId}/expiry-alerts/run")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.expiry.ExpiryAlertPreviewDto> runExpiryAlerts(
            @PathVariable Long businessId) {
        return ResponseEntity.ok(expiryNotificationService.runForBusiness(businessId));
    }

    private void assertExpiryReader(Authentication authentication, Long businessId) {
        if (authentication == null || authentication.getName() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sesión requerida");
        }
        boolean superAdmin = authentication.getAuthorities().stream()
                .anyMatch(a -> "ROLE_SUPER_ADMIN".equals(a.getAuthority()));
        if (superAdmin) return;
        com.improvementsolutions.model.User user = userRepository.findByUsernameWithBusinesses(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Sin acceso a esta empresa"));
        boolean member = user.getBusinesses() != null && user.getBusinesses().stream()
                .anyMatch(b -> b.getId() != null && b.getId().equals(businessId));
        if (!member) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Sin acceso a esta empresa");
        }
    }

    @GetMapping("/{businessId}/birthday-greeting")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto> getBirthdayGreeting(
            @PathVariable Long businessId) {
        return ResponseEntity.ok(businessService.getBirthdayGreeting(businessId));
    }

    @PutMapping("/{businessId}/birthday-greeting")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto> updateBirthdayGreeting(
            @PathVariable Long businessId,
            @RequestBody com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto body) {
        return ResponseEntity.ok(businessService.saveBirthdayGreeting(businessId, body));
    }

    @GetMapping("/{businessId}/birthday-greeting/upcoming")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.birthday.BirthdayUpcomingDto> upcomingBirthdays(
            @PathVariable Long businessId) {
        try {
            return ResponseEntity.ok(birthdayGreetingNotificationService.upcoming(businessId));
        } catch (Exception e) {
            log.warn("[BirthdayUpcoming] Empresa {}: {}", businessId, e.getMessage());
            com.improvementsolutions.dto.birthday.BirthdayUpcomingDto empty =
                    new com.improvementsolutions.dto.birthday.BirthdayUpcomingDto();
            empty.setInfo("No se pudo cargar el listado de cumpleaños.");
            empty.setAnniversaryInfo("No se pudo cargar el listado de aniversarios.");
            return ResponseEntity.ok(empty);
        }
    }

    @PostMapping("/{businessId}/birthday-greeting/send-now")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.birthday.BirthdaySendResultDto> sendBirthdayGreetingNow(
            @PathVariable Long businessId) {
        return ResponseEntity.ok(birthdayGreetingNotificationService.sendNow(businessId));
    }

    @PostMapping("/{businessId}/birthday-greeting/test")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<com.improvementsolutions.dto.birthday.BirthdaySendResultDto> testGreeting(
            @PathVariable Long businessId,
            @RequestBody java.util.Map<String, Object> body) {
        String kind = body == null || body.get("kind") == null ? "" : String.valueOf(body.get("kind"));
        String email = body == null || body.get("email") == null ? "" : String.valueOf(body.get("email"));
        return ResponseEntity.ok(birthdayGreetingNotificationService.sendTest(businessId, kind, email));
    }

    @PutMapping("/{businessId}/birthday-greeting/employees/{employeeId}/email")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> updateGreetingEmployeeEmail(
            @PathVariable Long businessId,
            @PathVariable Long employeeId,
            @RequestBody java.util.Map<String, Object> body) {
        try {
            String email = body == null || body.get("email") == null ? "" : String.valueOf(body.get("email"));
            birthdayGreetingNotificationService.updateEmployeeEmail(businessId, employeeId, email);
            return ResponseEntity.ok(java.util.Map.of("email", email.trim()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Map.of("message", e.getMessage()));
        }
    }

    // === ENDPOINTS DE CONTACTOS DE EMERGENCIA (por empresa) ===
    @GetMapping("/{businessId}/emergency-contacts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<String> getEmergencyContacts(@PathVariable Long businessId) {
        String json = businessService.getEmergencyContacts(businessId);
        if (json == null || json.trim().isEmpty()) {
            json = "[]";
        }
        return ResponseEntity.ok(json);
    }

    @PutMapping("/{businessId}/emergency-contacts")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<String> updateEmergencyContacts(
            @PathVariable Long businessId,
            @RequestBody String contactsJson) {
        String saved = businessService.updateEmergencyContacts(businessId, contactsJson);
        return ResponseEntity.ok(saved);
    }

    // === ENDPOINTS PARA TIPOS DE VEHÍCULO ===
    @PostMapping("/{businessId}/tipo-vehiculo/{tipoVehiculoId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTipoVehiculoToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long tipoVehiculoId) {
        businessService.addTipoVehiculoToBusiness(businessId, tipoVehiculoId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de vehículo asignado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/tipo-vehiculo/{tipoVehiculoId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTipoVehiculoFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long tipoVehiculoId) {
        businessService.removeTipoVehiculoFromBusiness(businessId, tipoVehiculoId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Tipo de vehículo eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    // === ENDPOINTS PARA ESTADOS DE UNIDAD ===
    @PostMapping("/{businessId}/estado-unidad/{estadoUnidadId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addEstadoUnidadToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long estadoUnidadId) {
        businessService.addEstadoUnidadToBusiness(businessId, estadoUnidadId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Estado de unidad asignado exitosamente");
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{businessId}/estado-unidad/{estadoUnidadId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeEstadoUnidadFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long estadoUnidadId) {
        businessService.removeEstadoUnidadFromBusiness(businessId, estadoUnidadId);
        Map<String, String> response = new HashMap<>();
        response.put("message", "Estado de unidad eliminado exitosamente");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{businessId}/marca-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addMarcaVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addMarcaVehiculoToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/marca-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeMarcaVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeMarcaVehiculoFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/clase-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addClaseVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addClaseVehiculoToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/clase-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeClaseVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeClaseVehiculoFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/entidad-remitente/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addEntidadRemitente(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addEntidadRemitenteToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/entidad-remitente/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeEntidadRemitente(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeEntidadRemitenteFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Resumen de cuántos documentos tiene configurados cada tipo de la empresa. */
    @GetMapping("/{businessId}/tipo-vehiculo-documentos")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> summarizeTipoVehiculoDocumentos(@PathVariable Long businessId) {
        try {
            return ResponseEntity.ok(businessService.summarizeDocumentosPorTipo(businessId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Collections.singletonMap("message", e.getMessage()));
        }
    }

    @GetMapping("/{businessId}/tipo-vehiculo/{tipoVehiculoId}/documentos")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> listDocumentosByTipoVehiculo(
            @PathVariable Long businessId,
            @PathVariable Long tipoVehiculoId) {
        try {
            return ResponseEntity.ok(businessService.listDocumentosByTipoVehiculo(businessId, tipoVehiculoId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Collections.singletonMap("message", e.getMessage()));
        } catch (Exception e) {
            log.error("[Business] list documentos por tipo: {}", e.getMessage(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(java.util.Collections.singletonMap("message", "Error al listar documentos del tipo"));
        }
    }

    @PutMapping("/{businessId}/tipo-vehiculo/{tipoVehiculoId}/documentos")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> replaceDocumentosByTipoVehiculo(
            @PathVariable Long businessId,
            @PathVariable Long tipoVehiculoId,
            @RequestBody Map<String, Object> body) {
        try {
            @SuppressWarnings("unchecked")
            List<Object> raw = body != null && body.get("entidadRemitenteIds") instanceof List
                    ? (List<Object>) body.get("entidadRemitenteIds")
                    : List.of();
            List<Long> ids = raw.stream()
                    .filter(o -> o != null)
                    .map(o -> Long.valueOf(String.valueOf(o)))
                    .collect(Collectors.toList());
            return ResponseEntity.ok(businessService.replaceDocumentosByTipoVehiculo(businessId, tipoVehiculoId, ids));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(java.util.Collections.singletonMap("message", e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(java.util.Collections.singletonMap("message", "Error al guardar documentos del tipo"));
        }
    }

    @PostMapping("/{businessId}/tipo-combustible/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTipoCombustible(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addTipoCombustibleToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/tipo-combustible/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTipoCombustible(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeTipoCombustibleFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/color-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addColorVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addColorVehiculoToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/color-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeColorVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeColorVehiculoFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/transmision/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTransmision(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addTransmisionToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/transmision/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTransmision(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeTransmisionFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/propietario-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addPropietarioVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addPropietarioVehiculoToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/propietario-vehiculo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removePropietarioVehiculo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removePropietarioVehiculoFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/unidad-medida/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addUnidadMedida(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addUnidadMedidaToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/unidad-medida/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeUnidadMedida(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeUnidadMedidaFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/ubicacion-ruta/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addUbicacionRuta(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addUbicacionRutaToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/ubicacion-ruta/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeUbicacionRuta(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeUbicacionRutaFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/pais-origen/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addPaisOrigen(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addPaisOrigenToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/pais-origen/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removePaisOrigen(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removePaisOrigenFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/numero-eje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addNumeroEje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addNumeroEjeToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/numero-eje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeNumeroEje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeNumeroEjeFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/configuracion-eje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addConfiguracionEje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addConfiguracionEjeToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/configuracion-eje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeConfiguracionEje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeConfiguracionEjeFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    // === GERENCIA DE VIAJES ===
    @PostMapping("/{businessId}/distancia-recorrer/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addDistanciaRecorrer(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addDistanciaRecorrerToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/distancia-recorrer/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeDistanciaRecorrer(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeDistanciaRecorrerFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/tipo-via/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTipoVia(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addTipoViaToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/tipo-via/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTipoVia(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeTipoViaFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula un ítem del catálogo global ISO 9001 (Configuración) a la empresa. */
    @PostMapping("/{businessId}/iso-9001-catalog-item/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addIso9001CatalogItemToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addIso9001CatalogItemToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/iso-9001-catalog-item/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeIso9001CatalogItemFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeIso9001CatalogItemFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula una Familia del catálogo Inventario-Bodega a la empresa. */
    @PostMapping("/{businessId}/epp-family/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addEppFamilyToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addEppFamilyToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/epp-family/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeEppFamilyFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeEppFamilyFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula una Sección del catálogo Inventario-Bodega a la empresa. */
    @PostMapping("/{businessId}/epp-section/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addEppSectionToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addEppSectionToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/epp-section/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeEppSectionFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeEppSectionFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula un proveedor global (Inventario-Bodega) a la empresa. */
    @PostMapping("/{businessId}/inventory-supplier-global/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addInventorySupplierGlobalToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addInventorySupplierGlobalToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/inventory-supplier-global/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeInventorySupplierGlobalFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeInventorySupplierGlobalFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula un Tipo de Entrada del catálogo Inventario-Bodega a la empresa. */
    @PostMapping("/{businessId}/inventory-entry-type/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addInventoryEntryTypeToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addInventoryEntryTypeToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/inventory-entry-type/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeInventoryEntryTypeFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeInventoryEntryTypeFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula un Tipo de Salida del catálogo Inventario-Bodega a la empresa. */
    @PostMapping("/{businessId}/inventory-output-type/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addInventoryOutputTypeToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addInventoryOutputTypeToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/inventory-output-type/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeInventoryOutputTypeFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeInventoryOutputTypeFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula un Tipo de Acontecimiento (Cambio EPP) a la empresa. */
    @PostMapping("/{businessId}/inventory-acontecimiento-type/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addInventoryAcontecimientoTypeToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addInventoryAcontecimientoTypeToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/inventory-acontecimiento-type/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeInventoryAcontecimientoTypeFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeInventoryAcontecimientoTypeFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /** Vincula un Estado del EPI (Cambio EPP) a la empresa. */
    @PostMapping("/{businessId}/inventory-estado-epi/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addInventoryEstadoEpiToBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.addInventoryEstadoEpiToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/inventory-estado-epi/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeInventoryEstadoEpiFromBusiness(
            @PathVariable Long businessId,
            @PathVariable Long id) {
        businessService.removeInventoryEstadoEpiFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/condicion-climatica/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addCondicionClimatica(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addCondicionClimaticaToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/condicion-climatica/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeCondicionClimatica(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeCondicionClimaticaFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/horario-circulacion/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addHorarioCirculacion(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addHorarioCirculacionToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/horario-circulacion/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeHorarioCirculacion(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeHorarioCirculacionFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/estado-carretera/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addEstadoCarretera(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addEstadoCarreteraToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/estado-carretera/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeEstadoCarretera(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeEstadoCarreteraFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/tipo-carga/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTipoCarga(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addTipoCargaToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/tipo-carga/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTipoCarga(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeTipoCargaFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/hora-conduccion/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addHoraConduccion(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addHoraConduccionToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/hora-conduccion/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeHoraConduccion(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeHoraConduccionFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/hora-descanso/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addHoraDescanso(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addHoraDescansoToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/hora-descanso/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeHoraDescanso(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeHoraDescansoFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/medio-comunicacion/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addMedioComunicacion(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addMedioComunicacionToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/medio-comunicacion/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeMedioComunicacion(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeMedioComunicacionFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/transporta-pasajero/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addTransportaPasajero(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addTransportaPasajeroToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/transporta-pasajero/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeTransportaPasajero(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeTransportaPasajeroFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/metodologia-riesgo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addMetodologiaRiesgo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addMetodologiaRiesgoToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }
    @DeleteMapping("/{businessId}/metodologia-riesgo/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeMetodologiaRiesgo(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeMetodologiaRiesgoFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/posible-riesgo-via/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addPosibleRiesgoVia(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addPosibleRiesgoViaToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/posible-riesgo-via/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removePosibleRiesgoVia(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removePosibleRiesgoViaFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/otros-peligros-viaje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addOtrosPeligrosViaje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addOtrosPeligrosViajeToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/otros-peligros-viaje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeOtrosPeligrosViaje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeOtrosPeligrosViajeFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    @PostMapping("/{businessId}/medida-control-tomada-viaje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> addMedidaControlTomadaViaje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.addMedidaControlTomadaViajeToBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Asignado"));
    }

    @DeleteMapping("/{businessId}/medida-control-tomada-viaje/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> removeMedidaControlTomadaViaje(@PathVariable Long businessId, @PathVariable Long id) {
        businessService.removeMedidaControlTomadaViajeFromBusiness(businessId, id);
        return ResponseEntity.ok(java.util.Collections.singletonMap("message", "Eliminado"));
    }

    /**
     * Serializa ítems de catálogo de gerencia de viajes con metodología y niveles NE/ND/NC,
     * alineado con lo que devuelve la API pública para que el administrador filtre por metodología en la empresa.
     */
    private Map<String, Object> toGerenciaViajeCatalogItemDto(Object e) {
        Map<String, Object> m = new HashMap<>();
        if (e == null) {
            return m;
        }
        Class<?> c = e.getClass();
        try {
            m.put("id", c.getMethod("getId").invoke(e));
        } catch (Exception ignored) {
        }
        try {
            m.put("name", c.getMethod("getName").invoke(e));
        } catch (Exception ignored) {
        }
        // Fallback: algunas entidades usan 'getNombre' en lugar de 'getName'
        try {
            Object nombre = c.getMethod("getNombre").invoke(e);
            if (nombre != null) {
                Object existing = m.get("name");
                if (existing == null || existing.toString().trim().isEmpty()) {
                    m.put("name", nombre);
                }
                m.put("nombre", nombre);
            }
        } catch (Exception ignored) {
        }
        try {
            m.put("description", c.getMethod("getDescription").invoke(e));
        } catch (Exception ignored) {
        }
        // Fallback: algunas entidades usan 'getDescripcion' en lugar de 'getDescription'
        try {
            Object descripcion = c.getMethod("getDescripcion").invoke(e);
            if (descripcion != null) {
                Object existing = m.get("description");
                if (existing == null || existing.toString().trim().isEmpty()) {
                    m.put("description", descripcion);
                }
                m.put("descripcion", descripcion);
            }
        } catch (Exception ignored) {
        }
        try {
            Object met = c.getMethod("getMetodologiaRiesgo").invoke(e);
            if (met != null) {
                Map<String, Object> mm = new HashMap<>();
                Class<?> mc = met.getClass();
                mm.put("id", mc.getMethod("getId").invoke(met));
                mm.put("name", mc.getMethod("getName").invoke(met));
                m.put("metodologiaRiesgo", mm);
            }
        } catch (Exception ignored) {
        }
        putNivelParametroIfPresent(m, e, "getNeNivel", "neNivel");
        putNivelParametroIfPresent(m, e, "getNdNivel", "ndNivel");
        putNivelParametroIfPresent(m, e, "getNcNivel", "ncNivel");
        return m;
    }

    private void putNivelParametroIfPresent(Map<String, Object> parent, Object entity, String getter, String jsonKey) {
        try {
            Object n = entity.getClass().getMethod(getter).invoke(entity);
            if (n == null) {
                return;
            }
            Map<String, Object> nm = new HashMap<>();
            Class<?> nc = n.getClass();
            nm.put("id", nc.getMethod("getId").invoke(n));
            try {
                nm.put("valor", nc.getMethod("getValor").invoke(n));
            } catch (Exception ignored) {
            }
            try {
                nm.put("nombre", nc.getMethod("getNombre").invoke(n));
            } catch (Exception ignored) {
            }
            parent.put(jsonKey, nm);
        } catch (Exception ignored) {
        }
    }

    private static <T> Stream<T> safeStream(Collection<T> collection) {
        return collection == null ? Stream.empty() : collection.stream();
    }
}
