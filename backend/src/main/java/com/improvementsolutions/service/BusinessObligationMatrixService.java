package com.improvementsolutions.service;

import com.improvementsolutions.model.Business;
import com.improvementsolutions.dto.ComplianceSummaryDTO;
import com.improvementsolutions.model.BusinessObligationMatrix;
import com.improvementsolutions.model.BusinessObligationMatrixVersion;
import com.improvementsolutions.model.ObligationMatrix;
import com.improvementsolutions.model.BusinessObligationMatrixFile;
import com.improvementsolutions.repository.BusinessObligationMatrixFileRepository;
import com.improvementsolutions.repository.BusinessObligationMatrixRepository;
import com.improvementsolutions.repository.BusinessObligationMatrixVersionRepository;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.repository.ObligationMatrixRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class BusinessObligationMatrixService {

    private final BusinessObligationMatrixRepository obligationMatrixRepository;
    private final BusinessRepository businessRepository;
    private final ObligationMatrixRepository obligationMatrixCatalogRepository;
    private final BusinessObligationMatrixVersionRepository versionRepository;
    private final BusinessObligationMatrixFileRepository fileRepository;

    public List<BusinessObligationMatrix> findAll() {
        return obligationMatrixRepository.findAll();
    }

    public Optional<BusinessObligationMatrix> findById(Long id) {
        return obligationMatrixRepository.findById(id);
    }

    @Transactional
    public List<BusinessObligationMatrix> findByBusinessId(Long businessId) {
        List<BusinessObligationMatrix> list = obligationMatrixRepository.findByBusinessId(businessId);
        boolean changed = false;
        for (BusinessObligationMatrix matrix : list) {
            Integer beforePercent = matrix.getProgressPercent();
            String beforeStatus = matrix.getStatus();
            Boolean beforeCompleted = matrix.isCompleted();
            LocalDateTime beforeEntry = matrix.getCreatedAt();
            String beforePriority = matrix.getPriority();
            if (resetIfExpired(matrix)) {
                changed = true;
            }
            applyProgressStatus(matrix);
            if (!java.util.Objects.equals(beforePercent, matrix.getProgressPercent())
                    || !java.util.Objects.equals(beforeStatus, matrix.getStatus())
                    || !java.util.Objects.equals(beforeCompleted, matrix.isCompleted())
                    || !java.util.Objects.equals(beforeEntry, matrix.getCreatedAt())
                    || !java.util.Objects.equals(beforePriority, matrix.getPriority())) {
                changed = true;
            }
        }
        if (changed) {
            obligationMatrixRepository.saveAll(list);
        }
        return list;
    }

    public List<BusinessObligationMatrix> findByBusinessIdAndStatus(Long businessId, String status) {
        return obligationMatrixRepository.findByBusinessIdAndStatus(businessId, status);
    }

    public List<BusinessObligationMatrix> findObligationsWithDueDateInRange(Long businessId, LocalDate startDate, LocalDate endDate) {
        return obligationMatrixRepository.findObligationsWithDueDateInRange(businessId, startDate, endDate);
    }

    public List<BusinessObligationMatrix> searchByNameOrDescription(Long businessId, String searchTerm) {
        return obligationMatrixRepository.searchByNameOrDescription(businessId, searchTerm);
    }

    @Transactional
    public BusinessObligationMatrix create(BusinessObligationMatrix obligationMatrix) {
        if (obligationMatrix.getBusiness() == null || obligationMatrix.getBusiness().getId() == null) {
            throw new RuntimeException("Debe especificar la empresa (business.id)");
        }
        if (obligationMatrix.getObligationMatrix() == null || obligationMatrix.getObligationMatrix().getId() == null) {
            throw new RuntimeException("Debe especificar la matriz de obligación (obligationMatrix.id)");
        }

        Long businessId = obligationMatrix.getBusiness().getId();
        Long catalogId = obligationMatrix.getObligationMatrix().getId();

        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));

        // Evitar duplicados activos
        if (obligationMatrixRepository.existsByBusiness_IdAndObligationMatrix_IdAndActiveTrue(businessId, catalogId)) {
            throw new RuntimeException("La matriz ya está asignada activamente a la empresa");
        }

        obligationMatrix.setBusiness(business);
        if (obligationMatrix.getStatus() == null || obligationMatrix.getStatus().isBlank()) {
            obligationMatrix.setStatus("PENDIENTE");
        }
        obligationMatrix.setCreatedAt(LocalDateTime.now());
        obligationMatrix.setUpdatedAt(LocalDateTime.now());

        return obligationMatrixRepository.save(obligationMatrix);
    }

    @Transactional
    public BusinessObligationMatrix update(Long id, BusinessObligationMatrix obligationMatrixDetails) {
        BusinessObligationMatrix obligationMatrix = obligationMatrixRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Matriz de obligaciones no encontrada"));

        LocalDate incomingDue = obligationMatrixDetails.getDueDate() != null
                ? obligationMatrixDetails.getDueDate()
                : obligationMatrix.getDueDate();
        boolean nuevaVigencia = incomingDue != null && incomingDue.isAfter(LocalDate.now());
        boolean reinicio = false;
        if (!nuevaVigencia) {
            reinicio = resetIfExpired(obligationMatrix);
        }

        archivePreviousState(obligationMatrix, obligationMatrixDetails);

        // NO cambiar: obligationMatrix (catálogo)
        // Permitir que ADMIN (a través del controlador) actualice nombre y descripción si vienen presentes
        if (obligationMatrixDetails.getName() != null) {
            obligationMatrix.setName(obligationMatrixDetails.getName());
        }
        if (obligationMatrixDetails.getDescription() != null) {
            obligationMatrix.setDescription(obligationMatrixDetails.getDescription());
        }

        // Actualizar solo campos permitidos si vienen en el payload
        // Permitir actualizar la fecha de ingreso desde la UI de admin
        if (!reinicio && obligationMatrixDetails.getCreatedAt() != null) {
            obligationMatrix.setCreatedAt(obligationMatrixDetails.getCreatedAt());
        }
        if (obligationMatrixDetails.getObservations() != null) {
            obligationMatrix.setObservations(obligationMatrixDetails.getObservations());
        }
        if (obligationMatrixDetails.getObligationType() != null) {
            obligationMatrix.setObligationType(obligationMatrixDetails.getObligationType());
        }
        if (obligationMatrixDetails.getDueDate() != null) {
            obligationMatrix.setDueDate(obligationMatrixDetails.getDueDate());
        }
        if (!reinicio && obligationMatrixDetails.getPriority() != null) {
            obligationMatrix.setPriority(obligationMatrixDetails.getPriority());
        }
        if (obligationMatrixDetails.getResponsiblePerson() != null) {
            obligationMatrix.setResponsiblePerson(obligationMatrixDetails.getResponsiblePerson());
        }
        if (!reinicio && obligationMatrixDetails.getProgressPercent() != null) {
            int percent = Math.max(0, Math.min(100, obligationMatrixDetails.getProgressPercent()));
            obligationMatrix.setProgressPercent(percent);
        }
        if (!reinicio) {
            applyProgressStatus(obligationMatrix);
        }

        obligationMatrix.setUpdatedAt(LocalDateTime.now());
        return obligationMatrixRepository.save(obligationMatrix);
    }

    private void archivePreviousState(BusinessObligationMatrix current, BusinessObligationMatrix incoming) {
        if (incoming == null || !obligationChanged(current, incoming)) {
            return;
        }
        BusinessObligationMatrixVersion snapshot = new BusinessObligationMatrixVersion();
        snapshot.setBusinessObligationMatrix(current);
        snapshot.setVersion(current.getCurrentVersion() != null ? current.getCurrentVersion() : 1);
        snapshot.setName(current.getName());
        snapshot.setDescription(current.getDescription());
        snapshot.setObservations(current.getObservations());
        snapshot.setDueDate(current.getDueDate());
        snapshot.setStatus(current.getStatus());
        snapshot.setPriority(current.getPriority());
        snapshot.setProgressPercent(current.getProgressPercent());
        snapshot.setResponsiblePerson(current.getResponsiblePerson());
        snapshot.setCompleted(current.isCompleted());
        snapshot.setCompletionDate(current.getCompletionDate());
        snapshot.setEntryDate(current.getCreatedAt());
        snapshot.setCreatedAt(LocalDateTime.now());
        versionRepository.save(snapshot);
    }

    private boolean obligationChanged(BusinessObligationMatrix current, BusinessObligationMatrix incoming) {
        if (incoming.getDueDate() != null && !incoming.getDueDate().equals(current.getDueDate())) return true;
        if (incoming.getPriority() != null && !incoming.getPriority().equals(current.getPriority())) return true;
        if (incoming.getObservations() != null && !incoming.getObservations().equals(nullToEmpty(current.getObservations()))) return true;
        if (incoming.getCreatedAt() != null) {
            LocalDate incomingDay = incoming.getCreatedAt().toLocalDate();
            LocalDate currentDay = current.getCreatedAt() != null ? current.getCreatedAt().toLocalDate() : null;
            if (!incomingDay.equals(currentDay)) return true;
        }
        if (incoming.getProgressPercent() != null && !incoming.getProgressPercent().equals(current.getProgressPercent())) return true;
        return false;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    /**
     * Al llegar a 0 días: fecha de ingreso vacía, 0 %, prioridad alta, pendiente
     * y los documentos pasan al historial. Ocurre una sola vez por fecha de vencimiento.
     */
    @Scheduled(cron = "0 5 0 * * *", zone = "America/Guayaquil")
    @Transactional
    public void resetExpiredObligations() {
        for (BusinessObligationMatrix matrix : obligationMatrixRepository.findAll()) {
            if (resetIfExpired(matrix)) {
                obligationMatrixRepository.save(matrix);
            }
        }
    }

    private boolean resetIfExpired(BusinessObligationMatrix matrix) {
        LocalDate due = matrix.getDueDate();
        if (due == null || due.isAfter(LocalDate.now())) {
            return false;
        }
        if (due.equals(matrix.getLastAutoResetDue())) {
            return false;
        }
        snapshotCurrent(matrix);
        matrix.setCreatedAt(null);
        matrix.setProgressPercent(0);
        matrix.setPriority("ALTA");
        matrix.setStatus("PENDIENTE");
        matrix.setCompleted(false);
        matrix.setCompletionDate(null);
        matrix.setLastAutoResetDue(due);
        matrix.setUpdatedAt(LocalDateTime.now());
        moveCurrentFilesToHistory(matrix.getId());
        return true;
    }

    private void snapshotCurrent(BusinessObligationMatrix current) {
        BusinessObligationMatrixVersion snapshot = new BusinessObligationMatrixVersion();
        snapshot.setBusinessObligationMatrix(current);
        snapshot.setVersion(current.getCurrentVersion() != null ? current.getCurrentVersion() : 1);
        snapshot.setName(current.getName());
        snapshot.setDescription(current.getDescription());
        snapshot.setObservations(current.getObservations());
        snapshot.setDueDate(current.getDueDate());
        snapshot.setStatus(current.getStatus());
        snapshot.setPriority(current.getPriority());
        snapshot.setProgressPercent(current.getProgressPercent());
        snapshot.setResponsiblePerson(current.getResponsiblePerson());
        snapshot.setCompleted(current.isCompleted());
        snapshot.setCompletionDate(current.getCompletionDate());
        snapshot.setEntryDate(current.getCreatedAt());
        snapshot.setCreatedAt(LocalDateTime.now());
        versionRepository.save(snapshot);
    }

    private void moveCurrentFilesToHistory(Long matrixId) {
        if (matrixId == null) {
            return;
        }
        for (BusinessObligationMatrixFile file : fileRepository.findByBusinessObligationMatrixId(matrixId)) {
            String desc = file.getDescription() == null ? "" : file.getDescription();
            if (desc.contains("[HISTORIAL]")) {
                continue;
            }
            String base = desc.replace("[PUBLIC]", "").replace("[HISTORIAL]", "").trim();
            file.setDescription(("[HISTORIAL] " + base).trim());
            file.setUpdatedAt(LocalDateTime.now());
            fileRepository.save(file);
        }
    }

    /**
     * 0 pendiente, 1 a 99 en proceso, 100 cumplido.
     * Si la fecha de vencimiento ya pasó y el avance no es 100, queda vencido.
     */
    private void applyProgressStatus(BusinessObligationMatrix matrix) {
        Integer stored = matrix.getProgressPercent();
        int percent;
        if (stored == null) {
            String current = matrix.getStatus() == null ? "" : matrix.getStatus().trim().toUpperCase();
            if ("CUMPLIDO".equals(current) || "CUMPLIDA".equals(current)) {
                percent = 100;
            } else if ("EN_PROCESO".equals(current) || "EN PROCESO".equals(current)) {
                percent = 50;
            } else {
                percent = 0;
            }
        } else {
            percent = stored;
        }
        percent = Math.max(0, Math.min(100, percent));
        matrix.setProgressPercent(percent);

        String status;
        if (percent >= 100) {
            status = "CUMPLIDO";
        } else if (percent <= 0) {
            status = "PENDIENTE";
        } else {
            status = "EN_PROCESO";
        }
        matrix.setStatus(status);
        matrix.setCompleted("CUMPLIDO".equals(status));
        if ("CUMPLIDO".equals(status) && matrix.getCompletionDate() == null) {
            matrix.setCompletionDate(LocalDateTime.now());
        }
    }

    @Transactional
    public void delete(Long id) {
        if (!obligationMatrixRepository.existsById(id)) {
            throw new RuntimeException("Matriz de obligaciones no encontrada");
        }
        obligationMatrixRepository.deleteById(id);
    }

    @Transactional
    public void updateStatus(Long id, String status) {
        BusinessObligationMatrix obligationMatrix = obligationMatrixRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Matriz de obligaciones no encontrada"));

        obligationMatrix.setStatus(status);
        obligationMatrix.setUpdatedAt(LocalDateTime.now());

        obligationMatrixRepository.save(obligationMatrix);
    }

    // Crear relación por empresa y catálogo con datos opcionales
    @Transactional
    public BusinessObligationMatrix createForBusinessAndCatalog(Long businessId, Long obligationMatrixId, BusinessObligationMatrix details) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        ObligationMatrix catalog = obligationMatrixCatalogRepository.findById(obligationMatrixId)
                .orElseThrow(() -> new RuntimeException("Matriz de obligación no encontrada"));

        if (obligationMatrixRepository.existsByBusiness_IdAndObligationMatrix_IdAndActiveTrue(businessId, obligationMatrixId)) {
            throw new RuntimeException("La matriz ya está asignada activamente a la empresa");
        }

        BusinessObligationMatrix entity = new BusinessObligationMatrix();
        entity.setBusiness(business);
        entity.setObligationMatrix(catalog);
        entity.setName(details != null && details.getName() != null ? details.getName() : catalog.getLegalCompliance());
        entity.setDescription(details != null && details.getDescription() != null ? details.getDescription() : catalog.getDescription());
        entity.setObservations(details != null ? details.getObservations() : null);
        entity.setObligationType(details != null ? details.getObligationType() : null);
        entity.setDueDate(details != null ? details.getDueDate() : null);
        entity.setPriority(details != null ? details.getPriority() : null);
        entity.setResponsiblePerson(details != null ? details.getResponsiblePerson() : null);
        entity.setCompleted(details != null && details.isCompleted());
        entity.setCompletionDate(details != null ? details.getCompletionDate() : null);
        entity.setStatus(details != null && details.getStatus() != null ? details.getStatus() : "PENDIENTE");
        entity.setCreatedAt(LocalDateTime.now());
        entity.setUpdatedAt(LocalDateTime.now());

        return obligationMatrixRepository.save(entity);
    }

    // Marcar cumplimiento
    @Transactional
    public void markCompletion(Long id, boolean completed) {
        BusinessObligationMatrix entity = obligationMatrixRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Matriz de obligaciones no encontrada"));
        entity.setCompleted(completed);
        entity.setCompletionDate(completed ? LocalDateTime.now() : null);
        entity.setUpdatedAt(LocalDateTime.now());
        obligationMatrixRepository.save(entity);
    }

    // === Versioning / Renewal ===
    @Transactional
    public BusinessObligationMatrix renew(Long id, BusinessObligationMatrix newDetails) {
        BusinessObligationMatrix current = obligationMatrixRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Matriz de obligaciones no encontrada"));

        // Snapshot current to versions
        BusinessObligationMatrixVersion snapshot = new BusinessObligationMatrixVersion();
        snapshot.setBusinessObligationMatrix(current);
        snapshot.setVersion(current.getCurrentVersion() != null ? current.getCurrentVersion() : 1);
        snapshot.setName(current.getName());
        snapshot.setDescription(current.getDescription());
        snapshot.setObservations(current.getObservations());
        snapshot.setDueDate(current.getDueDate());
        snapshot.setStatus(current.getStatus());
        snapshot.setPriority(current.getPriority());
        snapshot.setResponsiblePerson(current.getResponsiblePerson());
        snapshot.setCompleted(current.isCompleted());
        snapshot.setCompletionDate(current.getCompletionDate());
        snapshot.setEntryDate(current.getCreatedAt());
        snapshot.setCreatedAt(LocalDateTime.now());
        versionRepository.save(snapshot);

        // Increment version and apply new details
        int newVersion = (current.getCurrentVersion() != null ? current.getCurrentVersion() : 1) + 1;
        current.setCurrentVersion(newVersion);

        if (newDetails != null) {
            if (newDetails.getName() != null) current.setName(newDetails.getName());
            if (newDetails.getDescription() != null) current.setDescription(newDetails.getDescription());
            if (newDetails.getObservations() != null) current.setObservations(newDetails.getObservations());
            if (newDetails.getDueDate() != null) current.setDueDate(newDetails.getDueDate());
            if (newDetails.getPriority() != null) current.setPriority(newDetails.getPriority());
            if (newDetails.getResponsiblePerson() != null) current.setResponsiblePerson(newDetails.getResponsiblePerson());
            if (newDetails.getStatus() != null) current.setStatus(newDetails.getStatus());
            if (newDetails.getCreatedAt() != null) current.setCreatedAt(newDetails.getCreatedAt());
        } else {
            // Reset to default status if not provided
            current.setStatus("PENDIENTE");
        }

        // A new version starts as not completed
        current.setCompleted(false);
        current.setCompletionDate(null);
        current.setUpdatedAt(LocalDateTime.now());

        return obligationMatrixRepository.save(current);
    }

    public List<BusinessObligationMatrixVersion> listVersions(Long matrixId) {
        return versionRepository.findByBusinessObligationMatrix_IdOrderByVersionAsc(matrixId);
    }

    // === Compliance summary for gauge chart ===
    public ComplianceSummaryDTO getComplianceSummary(Long businessId) {
        List<BusinessObligationMatrix> list = obligationMatrixRepository.findByBusinessId(businessId);
        int total = list != null ? list.size() : 0;
        int completed = 0;
        if (list != null) {
            for (BusinessObligationMatrix m : list) {
                String st = m.getStatus();
                boolean byStatus = false;
                if (st != null) {
                    String s = st.trim();
                    String su = s.toUpperCase();
                    // Accept CUMPLIDO/CUMPLIDA and small variants containing the root
                    byStatus = su.contains("CUMPLID");
                }
                boolean byFlag = m.isCompleted();
                boolean expired = m.getDueDate() != null && !m.getDueDate().isAfter(java.time.LocalDate.now());
                if ((byStatus || byFlag) && !expired) {
                    completed++;
                }
            }
        }
        double percentage = total > 0 ? (completed * 100.0) / total : 0.0;
        return new ComplianceSummaryDTO(total, completed, percentage);
    }
}
