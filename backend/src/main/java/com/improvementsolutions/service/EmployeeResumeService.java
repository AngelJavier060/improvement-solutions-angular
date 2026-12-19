package com.improvementsolutions.service;

import com.improvementsolutions.dto.EmployeeResumeDto;
import com.improvementsolutions.dto.EmployeeResumeItemDto;
import com.improvementsolutions.model.BusinessEmployee;
import com.improvementsolutions.model.EmployeeResumeItem;
import com.improvementsolutions.repository.BusinessEmployeeRepository;
import com.improvementsolutions.repository.EmployeeResumeItemRepository;
import com.improvementsolutions.storage.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmployeeResumeService {

    private static final int MAX_BYTES = 4 * 1024 * 1024;

    private final BusinessEmployeeRepository employeeRepository;
    private final EmployeeResumeItemRepository itemRepository;
    private final StorageService storageService;

    @Transactional(readOnly = true)
    public EmployeeResumeDto get(Long businessEmployeeId) {
        BusinessEmployee employee = employee(businessEmployeeId);
        EmployeeResumeDto out = new EmployeeResumeDto();
        out.setProfile(blank(employee.getProfessionalProfile()));
        for (EmployeeResumeItem item : itemRepository.findByBusinessEmployeeIdOrderByIdDesc(businessEmployeeId)) {
            EmployeeResumeItemDto dto = toDto(item);
            switch (item.getSection()) {
                case "EDUCATION" -> out.getEducation().add(dto);
                case "SKILL" -> out.getSkills().add(dto);
                case "REFERENCE" -> out.getReferences().add(dto);
                default -> out.getExperience().add(dto);
            }
        }
        return out;
    }

    @Transactional
    public EmployeeResumeDto saveProfile(Long businessEmployeeId, String profile) {
        BusinessEmployee employee = employee(businessEmployeeId);
        String text = blank(profile);
        if (text.length() > 900) text = text.substring(0, 900);
        employee.setProfessionalProfile(text);
        employeeRepository.save(employee);
        return get(businessEmployeeId);
    }

    @Transactional
    public EmployeeResumeItemDto create(Long businessEmployeeId, String section, EmployeeResumeItemDto body, MultipartFile file) {
        BusinessEmployee employee = employee(businessEmployeeId);
        EmployeeResumeItem item = new EmployeeResumeItem();
        item.setBusinessEmployee(employee);
        apply(item, section, body);
        attach(item, file, false);
        return toDto(itemRepository.save(item));
    }

    @Transactional
    public EmployeeResumeItemDto update(Long id, String section, EmployeeResumeItemDto body, MultipartFile file, boolean clearFile) {
        EmployeeResumeItem item = itemRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Registro no encontrado."));
        apply(item, section == null ? item.getSection() : section, body);
        attach(item, file, clearFile);
        return toDto(itemRepository.save(item));
    }

    @Transactional
    public void delete(Long id) {
        if (!itemRepository.existsById(id)) {
            throw new IllegalArgumentException("Registro no encontrado.");
        }
        itemRepository.deleteById(id);
    }

    private void apply(EmployeeResumeItem item, String section, EmployeeResumeItemDto body) {
        String kind = normalize(section);
        EmployeeResumeItemDto data = body == null ? new EmployeeResumeItemDto() : body;
        item.setSection(kind);
        item.setFileName(blank(item.getFileName()));
        switch (kind) {
            case "EDUCATION" -> {
                require(data.getTitle(), "El título es obligatorio.");
                require(data.getInstitution(), "La institución es obligatoria.");
                item.setTitle(trim(data.getTitle(), 180));
                item.setSubtitle(trim(data.getInstitution(), 180));
                item.setYearValue(trim(data.getYear(), 4));
                item.setDescription(null);
                item.setKind(null);
                item.setPhone(null);
            }
            case "SKILL" -> {
                require(data.getDetail(), "La habilidad es obligatoria.");
                require(data.getArea(), "El área es obligatoria.");
                item.setTitle(trim(data.getArea(), 180));
                item.setKind(null);
                item.setDescription(trim(data.getDetail(), 900));
                item.setSubtitle(null);
            }
            case "REFERENCE" -> {
                require(data.getName(), "El nombre es obligatorio.");
                String refKind = "personal".equalsIgnoreCase(data.getKind()) ? "personal" : "laboral";
                item.setKind(refKind);
                item.setTitle(trim(data.getName(), 180));
                item.setSubtitle(trim(data.getRelation(), 180));
                item.setPhone(trim(data.getPhone(), 40));
                item.setDescription(null);
            }
            default -> {
                require(data.getRole(), "El cargo es obligatorio.");
                require(data.getCompany(), "La empresa es obligatoria.");
                item.setSection("EXPERIENCE");
                item.setTitle(trim(data.getRole(), 180));
                item.setSubtitle(trim(data.getCompany(), 180));
                item.setPeriodFrom(trim(data.getFrom(), 7));
                item.setPeriodTo(trim(data.getTo(), 7));
                item.setDescription(trim(data.getDescription(), 900));
            }
        }
    }

    private void attach(EmployeeResumeItem item, MultipartFile file, boolean clearFile) {
        if (file != null && !file.isEmpty()) {
            if (file.getSize() > MAX_BYTES) {
                throw new IllegalArgumentException("El PDF no puede pasar de 4 MB.");
            }
            String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
            String type = file.getContentType() == null ? "" : file.getContentType();
            if (!original.toLowerCase(Locale.ROOT).endsWith(".pdf") && !type.toLowerCase(Locale.ROOT).contains("pdf")) {
                throw new IllegalArgumentException("El respaldo debe ser un PDF.");
            }
            String ext = original.contains(".") ? original.substring(original.lastIndexOf('.')) : ".pdf";
            try {
                String stored = storageService.store("employee-resume", file, UUID.randomUUID() + ext);
                item.setFilePath(stored);
                item.setFileName(original.isBlank() ? "respaldo.pdf" : original);
            } catch (Exception e) {
                throw new IllegalArgumentException("No se pudo guardar el PDF.");
            }
            return;
        }
        if (clearFile) {
            item.setFilePath(null);
            item.setFileName(null);
        }
    }

    private EmployeeResumeItemDto toDto(EmployeeResumeItem item) {
        EmployeeResumeItemDto dto = new EmployeeResumeItemDto();
        dto.setId(item.getId());
        dto.setFileName(blank(item.getFileName()));
        dto.setFilePath(blank(item.getFilePath()));
        switch (item.getSection()) {
            case "EDUCATION" -> {
                dto.setTitle(blank(item.getTitle()));
                dto.setInstitution(blank(item.getSubtitle()));
                dto.setYear(blank(item.getYearValue()));
            }
            case "SKILL" -> {
                String written = blank(item.getTitle());
                dto.setArea(written.isEmpty() ? blank(item.getKind()) : written);
                dto.setDetail(blank(item.getDescription()));
            }
            case "REFERENCE" -> {
                dto.setKind(blank(item.getKind()));
                dto.setName(blank(item.getTitle()));
                dto.setRelation(blank(item.getSubtitle()));
                dto.setPhone(blank(item.getPhone()));
            }
            default -> {
                dto.setRole(blank(item.getTitle()));
                dto.setCompany(blank(item.getSubtitle()));
                dto.setFrom(blank(item.getPeriodFrom()));
                dto.setTo(blank(item.getPeriodTo()));
                dto.setDescription(blank(item.getDescription()));
            }
        }
        return dto;
    }

    private BusinessEmployee employee(Long id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Trabajador no encontrado."));
    }

    private String normalize(String section) {
        String value = blank(section).toUpperCase(Locale.ROOT);
        if (value.equals("EDUCATION") || value.equals("SKILL") || value.equals("REFERENCE") || value.equals("EXPERIENCE")) {
            return value;
        }
        return "EXPERIENCE";
    }

    private void require(String value, String message) {
        if (blank(value).isEmpty()) throw new IllegalArgumentException(message);
    }

    private String trim(String value, int max) {
        String text = blank(value);
        return text.length() <= max ? text : text.substring(0, max);
    }

    private String blank(String value) {
        return value == null ? "" : value.trim();
    }
}
