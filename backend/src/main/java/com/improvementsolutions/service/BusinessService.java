package com.improvementsolutions.service;

import com.improvementsolutions.model.*;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.repository.UserRepository;
import com.improvementsolutions.repository.ObligationMatrixRepository;
import com.improvementsolutions.repository.BusinessObligationMatrixRepository;
import com.improvementsolutions.repository.CourseCertificationRepository;
import com.improvementsolutions.repository.CardCatalogRepository;
import com.improvementsolutions.repository.Iso9001CatalogItemRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BusinessService {
    private static final Logger log = LoggerFactory.getLogger(BusinessService.class);

    private final BusinessRepository businessRepository;
    private final UserRepository userRepository;
    private final ObligationMatrixRepository obligationMatrixRepository;
    private final BusinessObligationMatrixRepository businessObligationMatrixRepository;
    private final CourseCertificationRepository courseCertificationRepository;
    private final CardCatalogRepository cardCatalogRepository;
    private final com.improvementsolutions.storage.StorageService storageService;
    private final com.improvementsolutions.repository.TipoVehiculoRepository tipoVehiculoRepository;
    private final com.improvementsolutions.repository.EstadoUnidadRepository estadoUnidadRepository;
    private final com.improvementsolutions.repository.MarcaVehiculoRepository marcaVehiculoRepository;
    private final com.improvementsolutions.repository.ClaseVehiculoRepository claseVehiculoRepository;
    private final com.improvementsolutions.repository.EntidadRemitenteRepository entidadRemitenteRepository;
    private final com.improvementsolutions.repository.BusinessTipoVehiculoDocumentoRepository businessTipoVehiculoDocumentoRepository;
    private final com.improvementsolutions.repository.TipoCombustibleRepository tipoCombustibleRepository;
    private final com.improvementsolutions.repository.ColorVehiculoRepository colorVehiculoRepository;
    private final com.improvementsolutions.repository.TransmisionRepository transmisionRepository;
    private final com.improvementsolutions.repository.PropietarioVehiculoRepository propietarioVehiculoRepository;
    private final com.improvementsolutions.repository.UnidadMedidaRepository unidadMedidaRepository;
    private final com.improvementsolutions.repository.UbicacionRutaRepository ubicacionRutaRepository;
    private final com.improvementsolutions.repository.PaisOrigenRepository paisOrigenRepository;
    private final com.improvementsolutions.repository.NumeroEjeRepository numeroEjeRepository;
    private final com.improvementsolutions.repository.ConfiguracionEjeRepository configuracionEjeRepository;
    private final com.improvementsolutions.repository.DistanciaRecorrerRepository distanciaRecorrerRepository;
    private final com.improvementsolutions.repository.TipoViaRepository tipoViaRepository;
    private final com.improvementsolutions.repository.CondicionClimaticaRepository condicionClimaticaRepository;
    private final com.improvementsolutions.repository.HorarioCirculacionRepository horarioCirculacionRepository;
    private final com.improvementsolutions.repository.EstadoCarreteraRepository estadoCarreteraRepository;
    private final com.improvementsolutions.repository.TipoCargaRepository tipoCargaRepository;
    private final com.improvementsolutions.repository.HoraConduccionRepository horaConduccionRepository;
    private final com.improvementsolutions.repository.HoraDescansoRepository horaDescansoRepository;
    private final com.improvementsolutions.repository.MedioComunicacionRepository medioComunicacionRepository;
    private final com.improvementsolutions.repository.TransportaPasajeroRepository transportaPasajeroRepository;
    private final com.improvementsolutions.repository.MetodologiaRiesgoRepository metodologiaRiesgoRepository;
    private final com.improvementsolutions.repository.PosibleRiesgoViaRepository posibleRiesgoViaRepository;
    private final com.improvementsolutions.repository.OtrosPeligrosViajeRepository otrosPeligrosViajeRepository;
    private final com.improvementsolutions.repository.MedidaControlTomadaViajeRepository medidaControlTomadaViajeRepository;
    private final Iso9001CatalogItemRepository iso9001CatalogItemRepository;
    private final com.improvementsolutions.repository.EppFamilyRepository eppFamilyRepository;
    private final com.improvementsolutions.repository.EppSectionRepository eppSectionRepository;
    private final com.improvementsolutions.repository.inventory.InventorySupplierGlobalRepository inventorySupplierGlobalRepository;
    private final com.improvementsolutions.repository.InventoryEntryTypeRepository inventoryEntryTypeRepository;
    private final com.improvementsolutions.repository.InventoryOutputTypeRepository inventoryOutputTypeRepository;
    private final com.improvementsolutions.repository.InventoryAcontecimientoTypeRepository inventoryAcontecimientoTypeRepository;
    private final com.improvementsolutions.repository.InventoryEstadoEpiRepository inventoryEstadoEpiRepository;

    public List<Business> findAll() {
        return businessRepository.findAll();
    }

    public Optional<Business> findById(Long id) {
        return businessRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public Optional<Business> findByIdWithAllRelations(Long id) {
        Optional<Business> businessOpt = businessRepository.findByIdWithAllRelations(id);
        if (businessOpt.isPresent()) {
            Business business = businessOpt.get();
            // Load contractor companies separately to avoid MultipleBagFetchException
            Optional<Business> businessWithContractors = businessRepository.findByIdWithContractorCompanies(id);
            if (businessWithContractors.isPresent()) {
                business.setContractorCompanies(businessWithContractors.get().getContractorCompanies());
            }

            // Load contractor blocks and their contractor company via JOIN FETCH (separate query)
            Optional<Business> businessWithBlocks = businessRepository.findByIdWithContractorBlocksAndCompany(id);
            if (businessWithBlocks.isPresent()) {
                business.setContractorBlocks(businessWithBlocks.get().getContractorBlocks());
            }

            // Initialize lazy collections needed by controller outside of transaction
            try {
                // Basic collections fetched with JOIN FETCH, but force initialization explicitly
                if (business.getDepartments() != null) business.getDepartments().size();
                if (business.getPositions() != null) business.getPositions().size();
                if (business.getTypeDocuments() != null) business.getTypeDocuments().size();
                if (business.getTypeContracts() != null) business.getTypeContracts().size();
                if (business.getCourseCertifications() != null) business.getCourseCertifications().size();
                if (business.getCards() != null) business.getCards().size();
                if (business.getIessItems() != null) business.getIessItems().size();
                if (business.getUsers() != null) business.getUsers().size();
                if (business.getContractorCompanies() != null) business.getContractorCompanies().size();
                // Load obligation matrices and their nested catalog to avoid LazyInitializationException
                java.util.List<BusinessObligationMatrix> bomList = business.getBusinessObligationMatrices();
                if (bomList != null) {
                    bomList.size(); // triggers initialization
                    for (BusinessObligationMatrix bom : bomList) {
                        if (bom != null && bom.getObligationMatrix() != null) {
                            bom.getObligationMatrix().getId(); // initialize nested relation
                        }
                    }
                }
                // Load contractor blocks
                java.util.List<ContractorBlock> blocks = business.getContractorBlocks();
                if (blocks != null) {
                    blocks.size();
                    // Initialize nested contractorCompany for each block to avoid lazy issues during serialization
                    for (ContractorBlock block : blocks) {
                        if (block != null && block.getContractorCompany() != null) {
                            block.getContractorCompany().getId();
                        }
                    }
                }
                // Ensure user roles are initialized to prevent lazy loading during serialization
                if (business.getUsers() != null) {
                    for (User u : business.getUsers()) {
                        if (u != null && u.getRoles() != null) {
                            u.getRoles().size();
                        }
                    }
                }
                // Initialize maintenance ManyToMany lazy collections
                if (business.getTipoVehiculos() != null) business.getTipoVehiculos().size();
                if (business.getEstadoUnidades() != null) business.getEstadoUnidades().size();
                if (business.getMarcaVehiculos() != null) business.getMarcaVehiculos().size();
                if (business.getClaseVehiculos() != null) business.getClaseVehiculos().size();
                if (business.getEntidadRemitentes() != null) business.getEntidadRemitentes().size();
                if (business.getTipoCombustibles() != null) business.getTipoCombustibles().size();
                if (business.getColorVehiculos() != null) business.getColorVehiculos().size();
                if (business.getTransmisiones() != null) business.getTransmisiones().size();
                if (business.getPropietarioVehiculos() != null) business.getPropietarioVehiculos().size();
                if (business.getUnidadMedidas() != null) business.getUnidadMedidas().size();
                if (business.getUbicacionRutas() != null) business.getUbicacionRutas().size();
                if (business.getPaisOrigenes() != null) business.getPaisOrigenes().size();
                if (business.getNumeroEjes() != null) business.getNumeroEjes().size();
                if (business.getConfiguracionEjes() != null) business.getConfiguracionEjes().size();
                // Gerencia de Viajes
                if (business.getDistanciaRecorrers() != null) business.getDistanciaRecorrers().size();
                if (business.getTipoVias() != null) business.getTipoVias().size();
                if (business.getCondicionClimaticas() != null) business.getCondicionClimaticas().size();
                if (business.getHorarioCirculaciones() != null) business.getHorarioCirculaciones().size();
                if (business.getEstadoCarreteras() != null) business.getEstadoCarreteras().size();
                if (business.getTipoCargas() != null) business.getTipoCargas().size();
                if (business.getHoraConducciones() != null) business.getHoraConducciones().size();
                if (business.getHoraDescansos() != null) business.getHoraDescansos().size();
                if (business.getMedioComunicaciones() != null) business.getMedioComunicaciones().size();
                if (business.getTransportaPasajeros() != null) business.getTransportaPasajeros().size();
                if (business.getMetodologiaRiesgos() != null) business.getMetodologiaRiesgos().size();
                if (business.getPosiblesRiesgosVia() != null) business.getPosiblesRiesgosVia().size();
                if (business.getOtrosPeligrosViajeCatalogo() != null) business.getOtrosPeligrosViajeCatalogo().size();
                if (business.getMedidasControlTomadasViajeCatalogo() != null) business.getMedidasControlTomadasViajeCatalogo().size();
                if (business.getIso9001CatalogItems() != null) business.getIso9001CatalogItems().size();
                if (business.getEppFamilies() != null) business.getEppFamilies().size();
                if (business.getEppSections() != null) business.getEppSections().size();
                if (business.getInventorySupplierGlobals() != null) business.getInventorySupplierGlobals().size();
                if (business.getInventoryEntryTypes() != null) business.getInventoryEntryTypes().size();
                if (business.getInventoryOutputTypes() != null) business.getInventoryOutputTypes().size();
                if (business.getInventoryAcontecimientoTypes() != null) business.getInventoryAcontecimientoTypes().size();
                if (business.getInventoryEstadoEpis() != null) business.getInventoryEstadoEpis().size();
            } catch (Exception e) {
                log.warn("[BusinessService] Could not initialize obligation matrices for business {}: {}", id, e.getMessage());
            }
        }
        return businessOpt;
    }

    public Optional<Business> findByRuc(String ruc) {
        return businessRepository.findByRuc(ruc);
    }

    public List<Business> findByName(String name) {
        return businessRepository.findByNameContainingIgnoreCase(name);
    }

    public List<Business> findByUserId(Long userId) {
        return businessRepository.findBusinessesByUserId(userId);
    }

    @Transactional
    public Business create(Business business) {
        business.setRuc(trimToNull(business.getRuc()));
        business.setName(trimToNull(business.getName()));
        business.setNameShort(trimToNull(business.getNameShort()));
        business.setLegalRepresentative(trimToNull(business.getLegalRepresentative()));
        business.setEmail(trimToNull(business.getEmail()));
        business.setPhone(trimToNull(business.getPhone()));
        business.setAddress(trimToNull(business.getAddress()));
        business.setWebsite(emptyToNull(business.getWebsite()));
        business.setDescription(trimToNull(business.getDescription()));
        business.setCity(trimToNull(business.getCity()));
        business.setProvince(trimToNull(business.getProvince()));
        business.setCountry(trimToNull(business.getCountry()));
        business.setPostalCode(trimToNull(business.getPostalCode()));
        business.setSector(trimToNull(business.getSector()));
        business.setTaxId(trimToNull(business.getTaxId()));

        // Validaciones
        if (business.getRuc() == null || business.getRuc().isEmpty()) {
            throw new RuntimeException("El RUC es requerido");
        }
        if (!business.getRuc().matches("^[0-9]{13}$")) {
            throw new RuntimeException("El RUC debe tener exactamente 13 dígitos");
        }
        if (businessRepository.existsByRuc(business.getRuc())) {
            throw new RuntimeException("RUC ya está registrado");
        }
        if (business.getName() == null || business.getName().isEmpty()) {
            throw new RuntimeException("El nombre de la empresa es requerido");
        }
        if (business.getName().length() > 255) {
            throw new RuntimeException("La razón social tiene " + business.getName().length() + " caracteres y el máximo es 255");
        }
        if (business.getLegalRepresentative() == null || business.getLegalRepresentative().isEmpty()) {
            throw new RuntimeException("El representante legal es requerido");
        }
        if (business.getLegalRepresentative().length() > 255) {
            throw new RuntimeException("El representante legal tiene " + business.getLegalRepresentative().length() + " caracteres y el máximo es 255");
        }
        if (business.getEmail() == null || business.getEmail().isEmpty()) {
            throw new RuntimeException("El email es requerido");
        }
        if (business.getPhone() == null || business.getPhone().isEmpty()) {
            throw new RuntimeException("El teléfono es requerido");
        }
        if (business.getPhone().length() > 40) {
            throw new RuntimeException("El teléfono tiene " + business.getPhone().length() + " caracteres y el máximo es 40");
        }
        if (business.getAddress() != null && business.getAddress().length() > 2000) {
            throw new RuntimeException("La dirección tiene " + business.getAddress().length() + " caracteres y el máximo es 2000");
        }
        if (business.getDescription() != null && business.getDescription().length() > 8000) {
            throw new RuntimeException("La descripción tiene " + business.getDescription().length() + " caracteres y el máximo es 8000");
        }
        
        // Establecer valores por defecto
        business.setActive(true);
        business.setRegistrationDate(LocalDateTime.now());
        business.setCreatedAt(LocalDateTime.now());
        business.setUpdatedAt(LocalDateTime.now());
        
        // Si no se proporciona el nombre corto, generarlo del nombre
        if (business.getNameShort() == null || business.getNameShort().trim().isEmpty()) {
            business.setNameShort(business.getName().substring(0, Math.min(business.getName().length(), 50)));
        }
        
        return businessRepository.save(business);
    }

    private static String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String emptyToNull(String value) {
        return trimToNull(value);
    }

    @Transactional
    public Business update(Long id, Business businessDetails) {
        Business business = businessRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        // Validar que si se cambia el RUC, no exista ya
        if (!business.getRuc().equals(businessDetails.getRuc()) && 
                businessRepository.existsByRuc(businessDetails.getRuc())) {
            throw new RuntimeException("RUC ya está registrado");
        }
        
        // Validar campos requeridos
        if (businessDetails.getRuc() == null || businessDetails.getRuc().trim().isEmpty()) {
            throw new RuntimeException("El RUC es requerido");
        }
        if (businessDetails.getName() == null || businessDetails.getName().trim().isEmpty()) {
            throw new RuntimeException("El nombre de la empresa es requerido");
        }
        if (businessDetails.getLegalRepresentative() == null || businessDetails.getLegalRepresentative().trim().isEmpty()) {
            throw new RuntimeException("El representante legal es requerido");
        }
        if (businessDetails.getEmail() == null || businessDetails.getEmail().trim().isEmpty()) {
            throw new RuntimeException("El email es requerido");
        }
        if (businessDetails.getPhone() == null || businessDetails.getPhone().trim().isEmpty()) {
            throw new RuntimeException("El teléfono es requerido");
        }
        
        // Actualizar los campos
        business.setRuc(businessDetails.getRuc());
        business.setName(businessDetails.getName());
        business.setNameShort(businessDetails.getNameShort() != null ? 
            businessDetails.getNameShort() : 
            businessDetails.getName().substring(0, Math.min(businessDetails.getName().length(), 50)));
        business.setLegalRepresentative(businessDetails.getLegalRepresentative());
        business.setEmail(businessDetails.getEmail());
        business.setAddress(businessDetails.getAddress());
        business.setPhone(businessDetails.getPhone());
        business.setSecondaryPhone(businessDetails.getSecondaryPhone());
        business.setWebsite(businessDetails.getWebsite());
        business.setDescription(businessDetails.getDescription());
        business.setTradeName(businessDetails.getTradeName());
        business.setCommercialActivity(businessDetails.getCommercialActivity());
        business.setCity(trimToNull(businessDetails.getCity()));
        business.setProvince(trimToNull(businessDetails.getProvince()));
        business.setCountry(trimToNull(businessDetails.getCountry()));
        business.setPostalCode(trimToNull(businessDetails.getPostalCode()));
        business.setSector(trimToNull(businessDetails.getSector()));
        business.setTaxId(trimToNull(businessDetails.getTaxId()));
        business.setEmployeesCount(businessDetails.getEmployeesCount());
        
        // Solo actualiza el logo si se proporciona uno nuevo
        if (businessDetails.getLogo() != null && !businessDetails.getLogo().isEmpty()) {
            String oldLogo = business.getLogo();
            String newLogo = businessDetails.getLogo();
            if (oldLogo != null && !oldLogo.trim().isEmpty() && !oldLogo.equals(newLogo)) {
                try {
                    storageService.delete(oldLogo);
                    log.info("[BusinessService] Deleted old logo file: {}", oldLogo);
                } catch (Exception e) {
                    log.warn("[BusinessService] Could not delete old logo {}: {}", oldLogo, e.getMessage());
                }
            }
            business.setLogo(newLogo);
        }
        
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    @Transactional(readOnly = true)
    public com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto getBirthdayGreeting(Long businessId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        return toBirthdayDto(business);
    }

    @Transactional
    public com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto saveBirthdayGreeting(
            Long businessId,
            com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto dto) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.setBirthdayGreetingEnabled(dto != null && Boolean.TRUE.equals(dto.getEnabled()));
        String msg = dto != null ? dto.getMessage() : null;
        if (msg != null) {
            String t = msg.trim();
            if (t.length() > 500) t = t.substring(0, 500);
            business.setBirthdayGreetingMessage(t.isEmpty() ? null : t);
        }
        if (dto != null && dto.getShowPhoto() != null) {
            business.setBirthdayGreetingShowPhoto(dto.getShowPhoto());
        }
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
        return toBirthdayDto(business);
    }

    private com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto toBirthdayDto(Business business) {
        com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto d =
                new com.improvementsolutions.dto.birthday.BirthdayGreetingConfigDto();
        d.setEnabled(Boolean.TRUE.equals(business.getBirthdayGreetingEnabled()));
        d.setMessage(business.getBirthdayGreetingMessage());
        d.setShowPhoto(business.getBirthdayGreetingShowPhoto() == null
                || Boolean.TRUE.equals(business.getBirthdayGreetingShowPhoto()));
        return d;
    }

    @Transactional
    public void delete(Long id) {
        log.info("[BusinessService] Deleting business id={} ...", id);
        Business business = businessRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        log.info("[BusinessService] Current relations before cleanup: users={}, departments={}, positions={}, typeDocuments={}, typeContracts={}, courseCertifications={}, cards={}, iessItems={}, contractorCompanies={}, contractorBlocks={}, employees={}, obligationMatrices={}",
                (business.getUsers() == null ? 0 : business.getUsers().size()),
                (business.getDepartments() == null ? 0 : business.getDepartments().size()),
                (business.getPositions() == null ? 0 : business.getPositions().size()),
                (business.getTypeDocuments() == null ? 0 : business.getTypeDocuments().size()),
                (business.getTypeContracts() == null ? 0 : business.getTypeContracts().size()),
                (business.getCourseCertifications() == null ? 0 : business.getCourseCertifications().size()),
                (business.getCards() == null ? 0 : business.getCards().size()),
                (business.getIessItems() == null ? 0 : business.getIessItems().size()),
                (business.getContractorCompanies() == null ? 0 : business.getContractorCompanies().size()),
                (business.getContractorBlocks() == null ? 0 : business.getContractorBlocks().size()),
                (business.getEmployees() == null ? 0 : business.getEmployees().size()),
                (business.getBusinessObligationMatrices() == null ? 0 : business.getBusinessObligationMatrices().size()));

        // Desvincular usuarios (lado inverso)
        if (business.getUsers() != null && !business.getUsers().isEmpty()) {
            // Crear copia para evitar ConcurrentModification
            java.util.Set<com.improvementsolutions.model.User> usersCopy = new java.util.HashSet<>(business.getUsers());
            for (com.improvementsolutions.model.User u : usersCopy) {
                u.getBusinesses().remove(business);
                userRepository.save(u);
            }
            business.getUsers().clear();
        }
        log.info("[BusinessService] Detached users and cleared user links");

        // Limpiar relaciones ManyToMany (tablas intermedias)
        if (business.getDepartments() != null) business.getDepartments().clear();
        if (business.getPositions() != null) business.getPositions().clear();
        if (business.getTypeDocuments() != null) business.getTypeDocuments().clear();
        if (business.getTypeContracts() != null) business.getTypeContracts().clear();
        if (business.getCourseCertifications() != null) business.getCourseCertifications().clear();
        if (business.getCards() != null) business.getCards().clear();
        if (business.getIessItems() != null) business.getIessItems().clear();
        log.info("[BusinessService] Cleared ManyToMany relations (departments, positions, typeDocuments, typeContracts, courseCertifications, cards, iessItems)");

        // Limpiar contratistas y bloques
        business.setContractorCompanies(new java.util.ArrayList<>());
        business.setContractorBlocks(new java.util.ArrayList<>());
        log.info("[BusinessService] Cleared contractor companies and blocks relations");

        // Eliminar empleados (orphanRemoval)
        if (business.getEmployees() != null && !business.getEmployees().isEmpty()) {
            java.util.List<com.improvementsolutions.model.BusinessEmployee> employeesCopy = new java.util.ArrayList<>(business.getEmployees());
            for (com.improvementsolutions.model.BusinessEmployee be : employeesCopy) {
                business.removeEmployee(be);
            }
        }
        log.info("[BusinessService] Removed employees (orphan removal)");

        // Eliminar matrices de obligaciones y sus versiones (evitar FKs)
        try {
            // Primero, eliminar versiones que referencian matrices de esta empresa
            businessObligationMatrixRepository.hardDeleteVersionsByBusinessId(id);
            // Luego, eliminar todas las matrices (activas o inactivas) de esta empresa
            businessObligationMatrixRepository.hardDeleteAllByBusinessId(id);
            // Limpiar colección en memoria para el contexto JPA
            if (business.getBusinessObligationMatrices() != null) {
                business.getBusinessObligationMatrices().clear();
            }
            log.info("[BusinessService] Hard-deleted obligation matrices and versions for business {}", id);
        } catch (Exception e) {
            log.warn("[BusinessService] Could not hard-delete obligation matrices for business {}: {}", id, e.getMessage());
        }

        // Intentar eliminar el archivo de logo asociado si existe
        try {
            String logoPath = business.getLogo();
            if (logoPath != null && !logoPath.trim().isEmpty()) {
                // Acepta tanto "logos/archivo.png" como rutas limpias
                storageService.delete(logoPath);
                log.info("[BusinessService] Deleted logo file: {}", logoPath);
                business.setLogo(null);
            }
        } catch (Exception e) {
            log.warn("[BusinessService] Could not delete business logo for id {}: {}", id, e.getMessage());
        }

        // Persistir la limpieza de relaciones antes de eliminar
        businessRepository.save(business);
        log.info("[BusinessService] Persisted cleanup for business id={}", id);

        // Eliminar la empresa
        businessRepository.delete(business);
        // Forzar sincronización inmediata para observar en logs y consultas subsecuentes
        try {
            businessRepository.flush();
        } catch (Exception e) {
            log.warn("[BusinessService] Flush after delete failed for business {}: {}", id, e.getMessage());
        }

        boolean stillExists = false;
        try {
            stillExists = businessRepository.existsById(id);
        } catch (Exception e) {
            log.warn("[BusinessService] existsById check failed after delete for {}: {}", id, e.getMessage());
        }

        if (stillExists) {
            log.warn("[BusinessService] Business id={} STILL EXISTS after delete attempt", id);
        } else {
            log.info("[BusinessService] Business id={} deleted successfully", id);
        }
    }

    @Transactional
    public void addUserToBusiness(Long businessId, Long userId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
        
        business.getUsers().add(user);
        user.getBusinesses().add(business);
        
        businessRepository.save(business);
        userRepository.save(user);
    }    @Transactional
    public void removeUserFromBusiness(Long businessId, Long userId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("Usuario no encontrado"));
        
        business.getUsers().remove(user);
        user.getBusinesses().remove(business);
        
        businessRepository.save(business);
        userRepository.save(user);
    }
    
    // Métodos adicionales para el dashboard del administrador
    public Long countActiveBusinesses() {
        return businessRepository.countByActiveTrue();
    }

    public List<Business> findByRegistrationDateRange(LocalDateTime startDate, LocalDateTime endDate) {
        return businessRepository.findByRegistrationDateBetween(startDate, endDate);
    }

    public List<Business> findAllActiveBusinesses() {
        return businessRepository.findByActiveTrue();
    }

    public List<Business> searchBusinesses(String term) {
        return businessRepository.findByNameContainingIgnoreCaseOrRucContainingIgnoreCase(term, term);
    }

    @Transactional
    public void toggleBusinessStatus(Long businessId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.setActive(!business.isActive());
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    // === MÉTODOS PARA CURSOS Y CERTIFICACIONES ===
    @Transactional
    public Business addCourseCertificationToBusiness(Long businessId, Long courseCertificationId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        CourseCertification cc = courseCertificationRepository.findById(courseCertificationId)
                .orElseThrow(() -> new RuntimeException("Curso/Certificación no encontrado"));

        business.getCourseCertifications().add(cc);
        business.setUpdatedAt(LocalDateTime.now());

        return businessRepository.save(business);
    }

    @Transactional
    public void removeCourseCertificationFromBusiness(Long businessId, Long courseCertificationId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        business.getCourseCertifications().removeIf(cc -> cc.getId().equals(courseCertificationId));
        business.setUpdatedAt(LocalDateTime.now());

        businessRepository.save(business);
    }

    // === MÉTODOS PARA TARJETAS ===
    @Transactional
    public Business addCardToBusiness(Long businessId, Long cardId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        CardCatalog card = cardCatalogRepository.findById(cardId)
                .orElseThrow(() -> new RuntimeException("Tarjeta no encontrada"));

        business.getCards().add(card);
        business.setUpdatedAt(LocalDateTime.now());

        return businessRepository.save(business);
    }

    @Transactional
    public void removeCardFromBusiness(Long businessId, Long cardId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        business.getCards().removeIf(c -> c.getId().equals(cardId));
        business.setUpdatedAt(LocalDateTime.now());

        businessRepository.save(business);
    }

    // === REPLICACIÓN MULTI-EMPRESA ===
    @Transactional
    public void replicateObligationMatrices(Long sourceBusinessId, List<Long> targetBusinessIds) {
        if (targetBusinessIds == null || targetBusinessIds.isEmpty()) {
            throw new RuntimeException("La lista de empresas destino está vacía");
        }

        // Obtener matrices activas de la empresa origen
        List<BusinessObligationMatrix> sourceMatrices = businessObligationMatrixRepository.findByBusinessId(sourceBusinessId);

        for (Long targetId : targetBusinessIds) {
            Business target = businessRepository.findById(targetId)
                    .orElseThrow(() -> new RuntimeException("Empresa destino no encontrada: " + targetId));

            for (BusinessObligationMatrix src : sourceMatrices) {
                Long catalogId = (src.getObligationMatrix() != null) ? src.getObligationMatrix().getId() : null;
                if (catalogId == null) continue;

                // Evitar duplicado activo
                boolean exists = businessObligationMatrixRepository
                        .existsByBusiness_IdAndObligationMatrix_IdAndActiveTrue(targetId, catalogId);
                if (exists) continue;

                BusinessObligationMatrix clone = new BusinessObligationMatrix();
                clone.setBusiness(target);
                clone.setObligationMatrix(src.getObligationMatrix());
                clone.setName(src.getName());
                clone.setDescription(src.getDescription());
                clone.setObligationType(src.getObligationType());
                clone.setDueDate(src.getDueDate());
                clone.setStatus(src.getStatus());
                clone.setPriority(src.getPriority());
                clone.setResponsiblePerson(src.getResponsiblePerson());
                clone.setCompleted(src.isCompleted());
                clone.setCompletionDate(src.getCompletionDate());

                target.addBusinessObligationMatrix(clone);
            }

            target.setUpdatedAt(LocalDateTime.now());
            businessRepository.save(target);
        }
    }

    // === CARGA MASIVA DE MATRICES DE CATÁLOGO A UNA EMPRESA ===
    @Transactional
    public Business addObligationMatricesToBusinessBulk(Long businessId, List<Long> obligationCatalogIds) {
        if (obligationCatalogIds == null || obligationCatalogIds.isEmpty()) {
            return businessRepository.findById(businessId)
                    .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        }

        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        for (Long catalogId : obligationCatalogIds) {
            boolean exists = businessObligationMatrixRepository
                    .existsByBusiness_IdAndObligationMatrix_IdAndActiveTrue(businessId, catalogId);
            if (exists) continue;

            ObligationMatrix obligationMatrix = obligationMatrixRepository.findById(catalogId)
                    .orElseThrow(() -> new RuntimeException("Matriz de obligación no encontrada: " + catalogId));

            BusinessObligationMatrix bom = new BusinessObligationMatrix();
            bom.setBusiness(business);
            bom.setObligationMatrix(obligationMatrix);
            bom.setName(obligationMatrix.getLegalCompliance());
            bom.setDescription(obligationMatrix.getDescription());
            bom.setStatus("PENDIENTE");

            business.addBusinessObligationMatrix(bom);
        }

        business.setUpdatedAt(LocalDateTime.now());
        return businessRepository.save(business);
    }
    
    @Transactional
    public Business updateBusinessConfigurations(Long businessId, Set<Department> departments, 
            Set<Iess> iessItems, Set<Position> positions) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        business.setDepartments(departments);
        business.setIessItems(iessItems);
        business.setPositions(positions);
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    @Transactional
    public Business updateBusinessConfigurations(Long businessId, Set<Department> departments, 
            Set<Iess> iessItems, Set<Position> positions, ContractorCompany contractorCompany, 
            List<ContractorBlock> contractorBlocks) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        if (departments != null) business.setDepartments(departments);
        if (iessItems != null) business.setIessItems(iessItems);
        if (positions != null) business.setPositions(positions);
        
        // Compatibilidad hacia atrás: convertir una empresa contratista a lista
        if (contractorCompany != null) {
            business.setContractorCompanies(new ArrayList<>());
            business.getContractorCompanies().add(contractorCompany);
        }
        
        if (contractorBlocks != null) business.setContractorBlocks(contractorBlocks);
        
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }
    
    @Transactional
    public Business updateBusinessConfigurations(Long businessId, Set<Department> departments, 
            Set<Iess> iessItems, Set<Position> positions, List<ContractorCompany> contractorCompanies, 
            List<ContractorBlock> contractorBlocks) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        if (departments != null) business.setDepartments(departments);
        if (iessItems != null) business.setIessItems(iessItems);
        if (positions != null) business.setPositions(positions);
        if (contractorCompanies != null) business.setContractorCompanies(contractorCompanies);
        if (contractorBlocks != null) business.setContractorBlocks(contractorBlocks);
        
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    public List<User> getAllUsers() {
        return userRepository.findAll();
    }

    // === CONFIGURACIÓN DE MANTENIMIENTO (por empresa) ===
    @Transactional(readOnly = true)
    public String getMaintenanceConfig(Long businessId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        return business.getMaintenanceConfig();
    }

    @Transactional
    public String updateMaintenanceConfig(Long businessId, String maintenanceJson) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.setMaintenanceConfig(maintenanceJson);
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
        return maintenanceJson;
    }

    // === CONTACTOS DE EMERGENCIA (por empresa) ===
    @Transactional(readOnly = true)
    public String getEmergencyContacts(Long businessId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        return business.getEmergencyContacts();
    }

    @Transactional
    public String updateEmergencyContacts(Long businessId, String contactsJson) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        // Enforzar máximo 4 contactos si el JSON es un arreglo
        try {
            if (contactsJson != null && !contactsJson.trim().isEmpty()) {
                com.fasterxml.jackson.databind.ObjectMapper om = new com.fasterxml.jackson.databind.ObjectMapper();
                com.fasterxml.jackson.databind.JsonNode node = om.readTree(contactsJson);
                if (node.isArray() && node.size() > 4) {
                    throw new IllegalArgumentException("Máximo 4 contactos de emergencia por empresa");
                }
            }
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ignored) {
            // Si no es JSON válido, se guardará como texto plano; el front debe enviar JSON correcto
        }
        business.setEmergencyContacts(contactsJson);
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
        return contactsJson;
    }

    // === MÉTODOS PARA DEPARTAMENTOS ===
    @Transactional
    public Business addDepartmentToBusiness(Long businessId, Long departmentId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        // Buscar el departamento por ID (asumiendo que tienes un DepartmentRepository)
        // Por ahora, crearemos una lógica básica
        Department department = new Department();
        department.setId(departmentId);
        
        business.getDepartments().add(department);
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    @Transactional
    public void removeDepartmentFromBusiness(Long businessId, Long departmentId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        business.getDepartments().removeIf(dept -> dept.getId().equals(departmentId));
        business.setUpdatedAt(LocalDateTime.now());
        
        businessRepository.save(business);
    }

    // === MÉTODOS PARA CARGOS ===
    @Transactional
    public Business addPositionToBusiness(Long businessId, Long positionId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        Position position = new Position();
        position.setId(positionId);
        
        business.getPositions().add(position);
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    @Transactional
    public void removePositionFromBusiness(Long businessId, Long positionId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        business.getPositions().removeIf(pos -> pos.getId().equals(positionId));
        business.setUpdatedAt(LocalDateTime.now());
        
        businessRepository.save(business);
    }

    // === MÉTODOS PARA TIPOS DE DOCUMENTO ===
    @Transactional
    public Business addTypeDocumentToBusiness(Long businessId, Long typeDocumentId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        TypeDocument typeDocument = new TypeDocument();
        typeDocument.setId(typeDocumentId);
        
        business.getTypeDocuments().add(typeDocument);
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    @Transactional
    public void removeTypeDocumentFromBusiness(Long businessId, Long typeDocumentId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        business.getTypeDocuments().removeIf(typeDoc -> typeDoc.getId().equals(typeDocumentId));
        business.setUpdatedAt(LocalDateTime.now());
        
        businessRepository.save(business);
    }

    // === MÉTODOS PARA TIPOS DE CONTRATO ===
    @Transactional
    public Business addTypeContractToBusiness(Long businessId, Long typeContractId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        TypeContract typeContract = new TypeContract();
        typeContract.setId(typeContractId);
        
        business.getTypeContracts().add(typeContract);
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    @Transactional
    public void removeTypeContractFromBusiness(Long businessId, Long typeContractId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        business.getTypeContracts().removeIf(typeCont -> typeCont.getId().equals(typeContractId));
        business.setUpdatedAt(LocalDateTime.now());
        
        businessRepository.save(business);
    }

    // === MÉTODOS PARA MATRICES DE OBLIGACIONES ===
    @Transactional
    public Business addObligationMatrixToBusiness(Long businessId, Long obligationMatrixId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        
        ObligationMatrix obligationMatrix = obligationMatrixRepository.findById(obligationMatrixId)
                .orElseThrow(() -> new RuntimeException("Matriz de obligación no encontrada"));
        
        // Evitar duplicados: si ya existe una relación activa para esta matriz en la empresa, no crear otra
        boolean alreadyAssigned = business.getBusinessObligationMatrices().stream()
            .anyMatch(bom -> bom.getObligationMatrix() != null 
                    && obligationMatrixId.equals(bom.getObligationMatrix().getId())
                    && bom.isActive());
        if (alreadyAssigned) {
            // No crear duplicados; devolver el estado actual
            return business;
        }

        // Crear la relación intermedia
        BusinessObligationMatrix businessObligationMatrix = new BusinessObligationMatrix();
        businessObligationMatrix.setBusiness(business);
        businessObligationMatrix.setObligationMatrix(obligationMatrix);
        businessObligationMatrix.setName(obligationMatrix.getLegalCompliance());
        businessObligationMatrix.setDescription(obligationMatrix.getDescription());
        businessObligationMatrix.setStatus("PENDIENTE");
        
        business.addBusinessObligationMatrix(businessObligationMatrix);
        business.setUpdatedAt(LocalDateTime.now());
        
        return businessRepository.save(business);
    }

    @Transactional
    public void removeObligationMatrixFromBusiness(Long businessId, Long obligationMatrixId) {
        // 1) Eliminar físicamente duplicados INACTIVOS para evitar violar el índice único
        businessObligationMatrixRepository.hardDeleteInactiveByBusinessAndCatalog(businessId, obligationMatrixId);

        // 2) Aplicar soft delete al registro ACTIVO correspondiente
        int updated = businessObligationMatrixRepository.softDeleteActiveByBusinessAndCatalog(businessId, obligationMatrixId);
        if (updated == 0) {
            // No había registro activo; no es un error fatal, pero registramos el hecho
            // Puede haber sido ya eliminado previamente
        }

        // 3) Actualizar timestamp de la empresa
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    // === MÉTODOS PARA JORNADAS DE TRABAJO ===
    @Transactional
    public Business addWorkScheduleToBusiness(Long businessId, Long workScheduleId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        WorkSchedule ws = new WorkSchedule();
        ws.setId(workScheduleId);
        business.getWorkSchedules().add(ws);
        business.setUpdatedAt(LocalDateTime.now());
        return businessRepository.save(business);
    }

    @Transactional
    public void removeWorkScheduleFromBusiness(Long businessId, Long workScheduleId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.getWorkSchedules().removeIf(ws -> ws.getId().equals(workScheduleId));
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    @Transactional
    public Business addBloodTypeToBusiness(Long businessId, Long bloodTypeId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        BloodType bloodType = new BloodType();
        bloodType.setId(bloodTypeId);
        business.getBloodTypes().add(bloodType);
        business.setUpdatedAt(LocalDateTime.now());
        return businessRepository.save(business);
    }

    @Transactional
    public void removeBloodTypeFromBusiness(Long businessId, Long bloodTypeId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.getBloodTypes().removeIf(item -> item.getId().equals(bloodTypeId));
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    // === MÉTODOS PARA HORARIOS DE TRABAJO ===
    @Transactional
    public Business addWorkShiftToBusiness(Long businessId, Long workShiftId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        WorkShift wsh = new WorkShift();
        wsh.setId(workShiftId);
        business.getWorkShifts().add(wsh);
        business.setUpdatedAt(LocalDateTime.now());
        return businessRepository.save(business);
    }

    @Transactional
    public void removeWorkShiftFromBusiness(Long businessId, Long workShiftId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.getWorkShifts().removeIf(wsh -> wsh.getId().equals(workShiftId));
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    // === MÉTODOS PARA TIPOS DE VEHÍCULO ===
    @Transactional
    public void addTipoVehiculoToBusiness(Long businessId, Long tipoVehiculoId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        TipoVehiculo tipoVehiculo = tipoVehiculoRepository.findById(tipoVehiculoId)
                .orElseThrow(() -> new RuntimeException("Tipo de vehículo no encontrado"));
        business.addTipoVehiculo(tipoVehiculo);
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    @Transactional
    public void removeTipoVehiculoFromBusiness(Long businessId, Long tipoVehiculoId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        businessTipoVehiculoDocumentoRepository.deleteByBusinessAndTipo(businessId, tipoVehiculoId);
        business.getTipoVehiculos().removeIf(tv -> tv.getId().equals(tipoVehiculoId));
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    // === MÉTODOS PARA ESTADOS DE UNIDAD ===
    @Transactional
    public void addEstadoUnidadToBusiness(Long businessId, Long estadoUnidadId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        EstadoUnidad estadoUnidad = estadoUnidadRepository.findById(estadoUnidadId)
                .orElseThrow(() -> new RuntimeException("Estado de unidad no encontrado"));
        business.addEstadoUnidad(estadoUnidad);
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    @Transactional
    public void removeEstadoUnidadFromBusiness(Long businessId, Long estadoUnidadId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        business.getEstadoUnidades().removeIf(eu -> eu.getId().equals(estadoUnidadId));
        business.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(business);
    }

    @Transactional
    public void addMarcaVehiculoToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.MarcaVehiculo e = marcaVehiculoRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addMarcaVehiculo(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeMarcaVehiculoFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getMarcaVehiculos().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addClaseVehiculoToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.ClaseVehiculo e = claseVehiculoRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addClaseVehiculo(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeClaseVehiculoFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getClaseVehiculos().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addEntidadRemitenteToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.EntidadRemitente e = entidadRemitenteRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addEntidadRemitente(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional(readOnly = true)
    public java.util.List<com.improvementsolutions.model.EntidadRemitente> listEntidadRemitentesByBusinessId(Long businessId) {
        return entidadRemitenteRepository.findAllAssignedToBusiness(businessId);
    }

    @Transactional
    public void removeEntidadRemitenteFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        businessTipoVehiculoDocumentoRepository.deleteByBusinessAndEntidadRemitente(bId, id);
        b.getEntidadRemitentes().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addTipoCombustibleToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.TipoCombustible e = tipoCombustibleRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addTipoCombustible(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeTipoCombustibleFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getTipoCombustibles().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addColorVehiculoToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.ColorVehiculo e = colorVehiculoRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addColorVehiculo(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeColorVehiculoFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getColorVehiculos().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addTransmisionToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.Transmision e = transmisionRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addTransmision(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeTransmisionFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getTransmisiones().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addPropietarioVehiculoToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.PropietarioVehiculo e = propietarioVehiculoRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addPropietarioVehiculo(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removePropietarioVehiculoFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getPropietarioVehiculos().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addUnidadMedidaToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.UnidadMedida e = unidadMedidaRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addUnidadMedida(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeUnidadMedidaFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getUnidadMedidas().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addUbicacionRutaToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.UbicacionRuta e = ubicacionRutaRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addUbicacionRuta(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeUbicacionRutaFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getUbicacionRutas().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addPaisOrigenToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.PaisOrigen e = paisOrigenRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addPaisOrigen(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removePaisOrigenFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getPaisOrigenes().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addNumeroEjeToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.NumeroEje e = numeroEjeRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addNumeroEje(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeNumeroEjeFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getNumeroEjes().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addConfiguracionEjeToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.ConfiguracionEje e = configuracionEjeRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addConfiguracionEje(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeConfiguracionEjeFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getConfiguracionEjes().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    // === GERENCIA DE VIAJES ===
    @Transactional
    public void addDistanciaRecorrerToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.DistanciaRecorrer e = distanciaRecorrerRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addDistanciaRecorrer(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeDistanciaRecorrerFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getDistanciaRecorrers().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addTipoViaToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.TipoVia e = tipoViaRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addTipoVia(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeTipoViaFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getTipoVias().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addIso9001CatalogItemToBusiness(Long bId, Long catalogItemId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        Iso9001CatalogItem item = iso9001CatalogItemRepository.findById(catalogItemId)
                .orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addIso9001CatalogItem(item);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeIso9001CatalogItemFromBusiness(Long bId, Long catalogItemId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getIso9001CatalogItems().removeIf(m -> m.getId().equals(catalogItemId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addEppFamilyToBusiness(Long bId, Long familyId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        EppFamily family = eppFamilyRepository.findById(familyId)
                .orElseThrow(() -> new RuntimeException("Familia no encontrada"));
        b.addEppFamily(family);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeEppFamilyFromBusiness(Long bId, Long familyId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getEppFamilies().removeIf(f -> f.getId().equals(familyId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addEppSectionToBusiness(Long bId, Long sectionId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        EppSection section = eppSectionRepository.findById(sectionId)
                .orElseThrow(() -> new RuntimeException("Sección no encontrada"));
        b.addEppSection(section);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeEppSectionFromBusiness(Long bId, Long sectionId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getEppSections().removeIf(s -> s.getId().equals(sectionId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addInventorySupplierGlobalToBusiness(Long bId, Long supplierId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        var supplier = inventorySupplierGlobalRepository.findById(supplierId)
                .orElseThrow(() -> new RuntimeException("Proveedor no encontrado"));
        b.addInventorySupplierGlobal(supplier);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeInventorySupplierGlobalFromBusiness(Long bId, Long supplierId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getInventorySupplierGlobals().removeIf(s -> s.getId().equals(supplierId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addInventoryEntryTypeToBusiness(Long bId, Long typeId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        InventoryEntryType type = inventoryEntryTypeRepository.findById(typeId)
                .orElseThrow(() -> new RuntimeException("Tipo de entrada no encontrado"));
        b.addInventoryEntryType(type);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeInventoryEntryTypeFromBusiness(Long bId, Long typeId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getInventoryEntryTypes().removeIf(t -> t.getId().equals(typeId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addInventoryOutputTypeToBusiness(Long bId, Long typeId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        InventoryOutputType type = inventoryOutputTypeRepository.findById(typeId)
                .orElseThrow(() -> new RuntimeException("Tipo de salida no encontrado"));
        b.addInventoryOutputType(type);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeInventoryOutputTypeFromBusiness(Long bId, Long typeId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getInventoryOutputTypes().removeIf(t -> t.getId().equals(typeId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addInventoryAcontecimientoTypeToBusiness(Long bId, Long typeId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        InventoryAcontecimientoType type = inventoryAcontecimientoTypeRepository.findById(typeId)
                .orElseThrow(() -> new RuntimeException("Tipo de acontecimiento no encontrado"));
        b.addInventoryAcontecimientoType(type);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeInventoryAcontecimientoTypeFromBusiness(Long bId, Long typeId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getInventoryAcontecimientoTypes().removeIf(t -> t.getId().equals(typeId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addInventoryEstadoEpiToBusiness(Long bId, Long estadoId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        InventoryEstadoEpi estado = inventoryEstadoEpiRepository.findById(estadoId)
                .orElseThrow(() -> new RuntimeException("Estado del EPI no encontrado"));
        b.addInventoryEstadoEpi(estado);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeInventoryEstadoEpiFromBusiness(Long bId, Long estadoId) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getInventoryEstadoEpis().removeIf(t -> t.getId().equals(estadoId));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addCondicionClimaticaToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.CondicionClimatica e = condicionClimaticaRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addCondicionClimatica(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeCondicionClimaticaFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getCondicionClimaticas().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addHorarioCirculacionToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.HorarioCirculacion e = horarioCirculacionRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addHorarioCirculacion(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeHorarioCirculacionFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getHorarioCirculaciones().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addEstadoCarreteraToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.EstadoCarretera e = estadoCarreteraRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addEstadoCarretera(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeEstadoCarreteraFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getEstadoCarreteras().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addTipoCargaToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.TipoCarga e = tipoCargaRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addTipoCarga(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeTipoCargaFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getTipoCargas().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addHoraConduccionToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.HoraConduccion e = horaConduccionRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addHoraConduccion(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeHoraConduccionFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getHoraConducciones().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addHoraDescansoToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.HoraDescanso e = horaDescansoRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addHoraDescanso(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeHoraDescansoFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getHoraDescansos().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addMedioComunicacionToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.MedioComunicacion e = medioComunicacionRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addMedioComunicacion(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeMedioComunicacionFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getMedioComunicaciones().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addTransportaPasajeroToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.TransportaPasajero e = transportaPasajeroRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addTransportaPasajero(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeTransportaPasajeroFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getTransportaPasajeros().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addMetodologiaRiesgoToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.MetodologiaRiesgo e = metodologiaRiesgoRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addMetodologiaRiesgo(e); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }
    @Transactional
    public void removeMetodologiaRiesgoFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getMetodologiaRiesgos().removeIf(e -> e.getId().equals(id)); b.setUpdatedAt(LocalDateTime.now()); businessRepository.save(b);
    }

    @Transactional
    public void addPosibleRiesgoViaToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        com.improvementsolutions.model.PosibleRiesgoVia e = posibleRiesgoViaRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addPosibleRiesgoVia(e);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removePosibleRiesgoViaFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getPosiblesRiesgosVia().removeIf(e -> e.getId().equals(id));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addOtrosPeligrosViajeToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        OtrosPeligrosViaje e = otrosPeligrosViajeRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addOtrosPeligrosViaje(e);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeOtrosPeligrosViajeFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getOtrosPeligrosViajeCatalogo().removeIf(e -> e.getId().equals(id));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void addMedidaControlTomadaViajeToBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        MedidaControlTomadaViaje e = medidaControlTomadaViajeRepository.findById(id).orElseThrow(() -> new RuntimeException("No encontrado"));
        b.addMedidaControlTomadaViaje(e);
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    @Transactional
    public void removeMedidaControlTomadaViajeFromBusiness(Long bId, Long id) {
        Business b = businessRepository.findById(bId).orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        b.getMedidasControlTomadasViajeCatalogo().removeIf(e -> e.getId().equals(id));
        b.setUpdatedAt(LocalDateTime.now());
        businessRepository.save(b);
    }

    // === Documentos de flota por tipo de vehículo (por empresa) ===

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listDocumentosByTipoVehiculo(Long businessId, Long tipoVehiculoId) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
        assertTipoAssignedToBusiness(business, tipoVehiculoId);
        return businessTipoVehiculoDocumentoRepository
                .findEntidadRemitentesByBusinessAndTipo(businessId, tipoVehiculoId)
                .stream()
                .map(this::entidadRemitenteToMap)
                .collect(Collectors.toList());
    }

    /**
     * Reemplaza de forma atómica el set de documentos aplicables a un tipo
     * para la empresa. Si un documento del catálogo aún no está asignado a la
     * empresa, se asigna automáticamente al guardar.
     */
    @Transactional
    public List<Map<String, Object>> replaceDocumentosByTipoVehiculo(
            Long businessId, Long tipoVehiculoId, List<Long> entidadRemitenteIds) {
        Business business = businessRepository.findByIdWithAllRelations(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
        assertTipoAssignedToBusiness(business, tipoVehiculoId);

        TipoVehiculo tipo = tipoVehiculoRepository.findById(tipoVehiculoId)
                .orElseThrow(() -> new IllegalArgumentException("Tipo de vehículo no encontrado"));

        Set<Long> assignedErIds = new HashSet<>();
        if (business.getEntidadRemitentes() != null) {
            for (EntidadRemitente assigned : business.getEntidadRemitentes()) {
                if (assigned != null && assigned.getId() != null) {
                    assignedErIds.add(assigned.getId());
                }
            }
        }

        List<Long> desired = entidadRemitenteIds == null ? List.of() : entidadRemitenteIds.stream()
                .filter(id -> id != null && id > 0)
                .distinct()
                .collect(Collectors.toList());

        boolean assignedNew = false;
        for (Long erId : desired) {
            if (assignedErIds.contains(erId)) continue;
            EntidadRemitente er = entidadRemitenteRepository.findById(erId)
                    .orElseThrow(() -> new IllegalArgumentException("Documento no encontrado: " + erId));
            business.addEntidadRemitente(er);
            assignedErIds.add(erId);
            assignedNew = true;
        }
        if (assignedNew) {
            business.setUpdatedAt(LocalDateTime.now());
            businessRepository.save(business);
        }

        businessTipoVehiculoDocumentoRepository.deleteByBusinessAndTipo(businessId, tipoVehiculoId);
        // flush para respetar unique constraint al reinsertar
        businessTipoVehiculoDocumentoRepository.flush();

        for (Long erId : desired) {
            EntidadRemitente er = entidadRemitenteRepository.findById(erId)
                    .orElseThrow(() -> new IllegalArgumentException("Documento no encontrado: " + erId));
            BusinessTipoVehiculoDocumento row = BusinessTipoVehiculoDocumento.builder()
                    .business(business)
                    .tipoVehiculo(tipo)
                    .entidadRemitente(er)
                    .build();
            businessTipoVehiculoDocumentoRepository.save(row);
        }

        return listDocumentosByTipoVehiculo(businessId, tipoVehiculoId);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summarizeDocumentosPorTipo(Long businessId) {
        Business business = businessRepository.findByIdWithAllRelations(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada"));
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> items = new ArrayList<>();
        if (business.getTipoVehiculos() != null) {
            for (TipoVehiculo tv : business.getTipoVehiculos()) {
                if (tv == null || tv.getId() == null) continue;
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("tipoVehiculoId", tv.getId());
                row.put("tipoVehiculoName", tv.getName());
                row.put("documentCount", businessTipoVehiculoDocumentoRepository
                        .countByBusiness_IdAndTipoVehiculo_Id(businessId, tv.getId()));
                items.add(row);
            }
        }
        out.put("businessId", businessId);
        out.put("items", items);
        return out;
    }

    private void assertTipoAssignedToBusiness(Business business, Long tipoVehiculoId) {
        if (tipoVehiculoId == null) {
            throw new IllegalArgumentException("tipoVehiculoId es requerido");
        }
        boolean assigned = business.getTipoVehiculos() != null
                && business.getTipoVehiculos().stream()
                    .anyMatch(t -> t != null && tipoVehiculoId.equals(t.getId()));
        if (!assigned) {
            // Fallback: cargar con relaciones si el set no vino inicializado
            Business full = businessRepository.findByIdWithAllRelations(business.getId()).orElse(business);
            assigned = full.getTipoVehiculos() != null
                    && full.getTipoVehiculos().stream()
                        .anyMatch(t -> t != null && tipoVehiculoId.equals(t.getId()));
        }
        if (!assigned) {
            throw new IllegalArgumentException("El tipo de vehículo no está asignado a esta empresa");
        }
    }

    private Map<String, Object> entidadRemitenteToMap(EntidadRemitente e) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", e.getId());
        m.put("name", e.getName());
        m.put("description", e.getDescription());
        m.put("category", e.getCategoryOrDefault());
        return m;
    }

    @Transactional(readOnly = true)
    public long countDocumentosForTipo(Long businessId, Long tipoVehiculoId) {
        if (businessId == null || tipoVehiculoId == null) return 0;
        return businessTipoVehiculoDocumentoRepository.countByBusiness_IdAndTipoVehiculo_Id(businessId, tipoVehiculoId);
    }

    @Transactional(readOnly = true)
    public boolean isDocumentoApplicableToTipo(Long businessId, Long tipoVehiculoId, Long entidadRemitenteId) {
        if (businessId == null || tipoVehiculoId == null || entidadRemitenteId == null) return false;
        return businessTipoVehiculoDocumentoRepository
                .existsByBusiness_IdAndTipoVehiculo_IdAndEntidadRemitente_Id(businessId, tipoVehiculoId, entidadRemitenteId);
    }
}
