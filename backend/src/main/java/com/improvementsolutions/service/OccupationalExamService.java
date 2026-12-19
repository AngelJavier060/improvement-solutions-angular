package com.improvementsolutions.service;

import com.improvementsolutions.dto.OccupationalExamDto;
import com.improvementsolutions.model.Business;
import com.improvementsolutions.model.BusinessEmployee;
import com.improvementsolutions.model.OccupationalExam;
import com.improvementsolutions.repository.BusinessEmployeeRepository;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.repository.OccupationalExamRepository;
import com.improvementsolutions.storage.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class OccupationalExamService {

    private static final Set<String> TYPES = Set.of("PERIODICO", "PREOCUPACIONAL", "ALTURA", "REINTEGRO");
    private static final int MAX_BYTES = 4 * 1024 * 1024;

    private final OccupationalExamRepository examRepository;
    private final BusinessRepository businessRepository;
    private final BusinessEmployeeRepository employeeRepository;
    private final StorageService storageService;

    @Transactional(readOnly = true)
    public List<OccupationalExamDto> list(String ruc) {
        requireBusiness(ruc);
        return examRepository.findByBusinessRuc(ruc).stream().map(this::toDto).toList();
    }

    @Transactional
    public OccupationalExamDto create(String ruc, OccupationalExamDto body, MultipartFile file) {
        Business business = requireBusiness(ruc);
        OccupationalExam exam = new OccupationalExam();
        exam.setBusinessEmployee(employeeOf(business, body));
        apply(exam, body);
        attach(exam, file, false);
        return toDto(examRepository.save(exam));
    }

    @Transactional
    public OccupationalExamDto update(String ruc, Long id, OccupationalExamDto body, MultipartFile file, boolean clearFile) {
        Business business = requireBusiness(ruc);
        OccupationalExam exam = examOf(business, id);
        if (body != null && body.getBusinessEmployeeId() != null) {
            exam.setBusinessEmployee(employeeOf(business, body));
        }
        apply(exam, body);
        attach(exam, file, clearFile);
        return toDto(examRepository.save(exam));
    }

    @Transactional
    public void delete(String ruc, Long id) {
        OccupationalExam exam = examOf(requireBusiness(ruc), id);
        examRepository.delete(exam);
    }

    @Transactional(readOnly = true)
    public ExamFile file(String ruc, Long id) {
        OccupationalExam exam = examOf(requireBusiness(ruc), id);
        String path = exam.getFilePath() == null ? "" : exam.getFilePath().trim();
        if (path.isEmpty()) {
            throw new IllegalArgumentException("Este examen no tiene certificado adjunto.");
        }
        String name = exam.getFileName() == null ? "" : exam.getFileName().trim();
        if (name.isEmpty()) name = "certificado.pdf";
        return new ExamFile(storageService.loadAsResource(path), name);
    }

    public record ExamFile(Resource resource, String name) {}

    private OccupationalExam examOf(Business business, Long id) {
        OccupationalExam exam = examRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Examen no encontrado."));
        if (exam.getBusinessEmployee() == null
                || exam.getBusinessEmployee().getBusiness() == null
                || !business.getId().equals(exam.getBusinessEmployee().getBusiness().getId())) {
            throw new IllegalArgumentException("Examen no encontrado.");
        }
        return exam;
    }

    private Business requireBusiness(String ruc) {
        if (ruc == null || ruc.isBlank()) {
            throw new IllegalArgumentException("Empresa no indicada.");
        }
        return businessRepository.findByRuc(ruc.trim())
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada."));
    }

    private BusinessEmployee employeeOf(Business business, OccupationalExamDto body) {
        if (body == null || body.getBusinessEmployeeId() == null) {
            throw new IllegalArgumentException("Seleccione el trabajador.");
        }
        BusinessEmployee employee = employeeRepository.findDetailedById(body.getBusinessEmployeeId())
                .orElseGet(() -> employeeRepository.findById(body.getBusinessEmployeeId()).orElse(null));
        if (employee == null) {
            throw new IllegalArgumentException("Trabajador no encontrado.");
        }
        if (employee.getBusiness() == null || !business.getId().equals(employee.getBusiness().getId())) {
            throw new IllegalArgumentException("El trabajador no pertenece a esta empresa.");
        }
        return employee;
    }

    private void apply(OccupationalExam exam, OccupationalExamDto body) {
        OccupationalExamDto data = body == null ? new OccupationalExamDto() : body;
        String type = data.getExamType() == null ? "" : data.getExamType().trim().toUpperCase(Locale.ROOT);
        if (!TYPES.contains(type)) {
            throw new IllegalArgumentException("Elija el tipo de examen.");
        }
        if (data.getIssueDate() == null || data.getExpiryDate() == null) {
            throw new IllegalArgumentException("Indique la emisión y el vencimiento.");
        }
        if (data.getExpiryDate().isBefore(data.getIssueDate())) {
            throw new IllegalArgumentException("El vencimiento no puede ser anterior a la emisión.");
        }
        String title = data.getTitle() == null ? "" : data.getTitle().trim();
        if (title.isEmpty()) {
            title = defaultTitle(type);
        }
        if (title.length() > 180) {
            title = title.substring(0, 180);
        }
        String detail = data.getDetail() == null ? "" : data.getDetail().trim();
        if (detail.length() > 240) {
            detail = detail.substring(0, 240);
        }
        exam.setExamType(type);
        exam.setTitle(title);
        exam.setDetail(detail.isEmpty() ? defaultDetail(type) : detail);
        exam.setIssueDate(data.getIssueDate());
        exam.setExpiryDate(data.getExpiryDate());
    }

    private void attach(OccupationalExam exam, MultipartFile file, boolean clearFile) {
        if (file != null && !file.isEmpty()) {
            if (file.getSize() > MAX_BYTES) {
                throw new IllegalArgumentException("El PDF no puede pasar de 4 MB.");
            }
            String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
            String type = file.getContentType() == null ? "" : file.getContentType();
            if (!original.toLowerCase(Locale.ROOT).endsWith(".pdf") && !type.toLowerCase(Locale.ROOT).contains("pdf")) {
                throw new IllegalArgumentException("El certificado debe ser un PDF.");
            }
            String ext = original.contains(".") ? original.substring(original.lastIndexOf('.')) : ".pdf";
            try {
                String stored = storageService.store("occupational-exams", file, UUID.randomUUID() + ext);
                exam.setFilePath(stored);
                exam.setFileName(original.isBlank() ? "certificado.pdf" : original);
            } catch (Exception e) {
                throw new IllegalArgumentException("No se pudo guardar el PDF.");
            }
            return;
        }
        if (clearFile) {
            exam.setFilePath(null);
            exam.setFileName(null);
        }
    }

    private String defaultTitle(String type) {
        return switch (type) {
            case "PREOCUPACIONAL" -> "Certificado preocupacional";
            case "ALTURA" -> "Aptitud para trabajo en altura";
            case "REINTEGRO" -> "Certificado de reintegro laboral";
            default -> "Certificado de aptitud médica";
        };
    }

    private String defaultDetail(String type) {
        return switch (type) {
            case "PREOCUPACIONAL" -> "Ingreso";
            case "ALTURA" -> "Evaluación especializada";
            case "REINTEGRO" -> "Reintegro laboral";
            default -> "Evaluación periódica";
        };
    }

    private OccupationalExamDto toDto(OccupationalExam exam) {
        BusinessEmployee employee = exam.getBusinessEmployee();
        if (employee != null && employee.getId() != null) {
            employee = employeeRepository.findDetailedById(employee.getId()).orElse(employee);
        }
        OccupationalExamDto dto = new OccupationalExamDto();
        dto.setId(exam.getId());
        dto.setBusinessEmployeeId(employee == null ? null : employee.getId());
        dto.setEmployeeName(employeeName(employee));
        dto.setCedula(employee == null ? "" : employee.getCedula());
        dto.setPositionName(positionName(employee));
        dto.setDepartmentName(areaName(employee));
        dto.setImagePath(employee == null ? "" : employee.getImagePath());
        dto.setExamType(exam.getExamType());
        dto.setTitle(exam.getTitle());
        dto.setDetail(exam.getDetail());
        dto.setIssueDate(exam.getIssueDate());
        dto.setExpiryDate(exam.getExpiryDate());
        String fileName = exam.getFileName() == null ? "" : exam.getFileName().trim();
        String filePath = exam.getFilePath() == null ? "" : exam.getFilePath().trim();
        dto.setFileName(fileName);
        dto.setFilePath(filePath);
        dto.setHasFile(!filePath.isEmpty() || !fileName.isEmpty());
        return dto;
    }

    private String employeeName(BusinessEmployee employee) {
        if (employee == null) return "";
        String full = ((employee.getNombres() == null ? "" : employee.getNombres()) + " "
                + (employee.getApellidos() == null ? "" : employee.getApellidos())).trim();
        if (!full.isEmpty()) return full;
        return employee.getName() == null ? "" : employee.getName();
    }

    private String positionName(BusinessEmployee employee) {
        if (employee == null) return "";
        String legacy = employee.getPosition() == null ? "" : employee.getPosition().trim();
        if (!legacy.isEmpty()) return legacy;
        if (employee.getPositionEntity() != null && employee.getPositionEntity().getName() != null
                && !employee.getPositionEntity().getName().isBlank()) {
            return employee.getPositionEntity().getName().trim();
        }
        return "";
    }

    private String areaName(BusinessEmployee employee) {
        if (employee == null) return "";
        if (employee.getDepartment() != null && employee.getDepartment().getName() != null
                && !employee.getDepartment().getName().isBlank()) {
            return employee.getDepartment().getName().trim();
        }
        if (employee.getContractorBlock() != null && employee.getContractorBlock().getName() != null
                && !employee.getContractorBlock().getName().isBlank()) {
            return employee.getContractorBlock().getName().trim();
        }
        if (employee.getContractorCompany() != null && employee.getContractorCompany().getName() != null
                && !employee.getContractorCompany().getName().isBlank()) {
            return employee.getContractorCompany().getName().trim();
        }
        return "";
    }
}
