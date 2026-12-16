package com.improvementsolutions.service;

import com.improvementsolutions.model.BusinessCredentialDesign;
import com.improvementsolutions.repository.BusinessCredentialDesignRepository;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.storage.StorageService;
import lombok.RequiredArgsConstructor;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BusinessCredentialDesignService {

    public static final int SLOT_COUNT = 5;
    private static final long MAX_BYTES = 8L * 1024 * 1024;
    private static final String DIRECTORY = "credential-designs";

    private static final String DEFAULT_PRIMARY = "#1d4ed8";
    private static final String DEFAULT_ACCENT = "#f59e0b";

    private final BusinessCredentialDesignRepository repository;
    private final BusinessRepository businessRepository;
    private final StorageService storageService;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public Map<String, Object> list(Long businessId) {
        requireBusiness(businessId);
        Map<Integer, BusinessCredentialDesign> bySlot = new LinkedHashMap<>();
        for (BusinessCredentialDesign row : repository.findByBusinessIdOrderBySlotAsc(businessId)) {
            bySlot.put(row.getSlot(), row);
        }
        List<Map<String, Object>> slots = new ArrayList<>();
        for (int slot = 1; slot <= SLOT_COUNT; slot++) {
            slots.add(toSlot(slot, bySlot.get(slot)));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("slots", slots);
        body.put("primaryColor", readColor(businessId, "credential_primary_color", DEFAULT_PRIMARY));
        body.put("accentColor", readColor(businessId, "credential_accent_color", DEFAULT_ACCENT));
        return body;
    }

    @Transactional
    public Map<String, Object> updateColors(Long businessId, String primary, String accent) {
        requireBusiness(businessId);
        String primaryColor = normalizeColor(primary, DEFAULT_PRIMARY);
        String accentColor = normalizeColor(accent, DEFAULT_ACCENT);
        jdbc.execute("ALTER TABLE businesses ADD COLUMN IF NOT EXISTS credential_primary_color VARCHAR(20)");
        jdbc.execute("ALTER TABLE businesses ADD COLUMN IF NOT EXISTS credential_accent_color VARCHAR(20)");
        jdbc.update(
                "UPDATE businesses SET credential_primary_color = ?, credential_accent_color = ? WHERE id = ?",
                primaryColor, accentColor, businessId
        );
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("primaryColor", primaryColor);
        body.put("accentColor", accentColor);
        return body;
    }

    @Transactional
    public Map<String, Object> upload(Long businessId, int slot, MultipartFile file) {
        requireBusiness(businessId);
        requireSlot(slot);
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Selecciona una imagen PNG o JPG.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("La imagen supera 8 MB.");
        }
        String extension = extensionOf(file);
        String filename = "biz-" + businessId + "-slot-" + slot + "-" + UUID.randomUUID() + extension;
        String stored;
        try {
            stored = storageService.store(DIRECTORY, file, filename);
        } catch (Exception e) {
            throw new IllegalArgumentException("No se pudo guardar la imagen.");
        }

        BusinessCredentialDesign row = repository.findByBusinessIdAndSlot(businessId, slot)
                .orElseGet(BusinessCredentialDesign::new);
        String previous = row.getFilePath();
        boolean anyActive = repository.findByBusinessIdOrderBySlotAsc(businessId).stream()
                .anyMatch(item -> item.isActive() && item.getFilePath() != null && !item.getFilePath().isBlank());

        row.setBusinessId(businessId);
        row.setSlot(slot);
        row.setFilePath(stored);
        if (row.getLayout() == null || row.getLayout().isBlank()) {
            row.setLayout(defaultLayout(slot));
        }
        row.setUpdatedAt(LocalDateTime.now());
        if (!anyActive) {
            row.setActive(true);
        }
        repository.save(row);
        deleteQuiet(previous);
        return toSlot(slot, row);
    }

    @Transactional
    public Map<String, Object> activate(Long businessId, int slot) {
        requireBusiness(businessId);
        requireSlot(slot);
        BusinessCredentialDesign row = repository.findByBusinessIdAndSlot(businessId, slot)
                .orElseThrow(() -> new IllegalArgumentException("Ese diseño todavía no tiene imagen."));
        if (row.getFilePath() == null || row.getFilePath().isBlank()) {
            throw new IllegalArgumentException("Ese diseño todavía no tiene imagen.");
        }
        repository.deactivateAll(businessId);
        row.setActive(true);
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        return toSlot(slot, row);
    }

    @Transactional
    public Map<String, Object> savePlacement(Long businessId, int slot, String json) {
        requireBusiness(businessId);
        requireSlot(slot);
        if (json == null || json.length() > 20000) {
            throw new IllegalArgumentException("La distribución de la plantilla no es válida.");
        }
        try {
            if (!objectMapper.readTree(json).isArray()) {
                throw new IllegalArgumentException("La distribución de la plantilla no es válida.");
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("La distribución de la plantilla no es válida.");
        }
        BusinessCredentialDesign row = repository.findByBusinessIdAndSlot(businessId, slot)
                .orElseThrow(() -> new IllegalArgumentException("Ese diseño todavía no tiene imagen."));
        row.setPlacement(json);
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        return toSlot(slot, row);
    }

    @Transactional
    public Map<String, Object> updateLayout(Long businessId, int slot, String layout) {
        requireBusiness(businessId);
        requireSlot(slot);
        String normalized = normalizeLayout(layout);
        BusinessCredentialDesign row = repository.findByBusinessIdAndSlot(businessId, slot)
                .orElseThrow(() -> new IllegalArgumentException("Ese diseño todavía no tiene imagen."));
        row.setLayout(normalized);
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        return toSlot(slot, row);
    }

    @Transactional
    public void clear(Long businessId, int slot) {
        requireBusiness(businessId);
        requireSlot(slot);
        BusinessCredentialDesign row = repository.findByBusinessIdAndSlot(businessId, slot).orElse(null);
        if (row == null) return;
        deleteQuiet(row.getFilePath());
        repository.delete(row);
    }

    @Transactional(readOnly = true)
    public Resource loadFile(Long businessId, int slot) {
        requireSlot(slot);
        BusinessCredentialDesign row = repository.findByBusinessIdAndSlot(businessId, slot)
                .orElseThrow(() -> new IllegalArgumentException("Diseño no encontrado."));
        if (row.getFilePath() == null || row.getFilePath().isBlank()) {
            throw new IllegalArgumentException("Diseño no encontrado.");
        }
        return storageService.loadAsResource(row.getFilePath());
    }

    @Transactional(readOnly = true)
    public String contentType(Long businessId, int slot) {
        BusinessCredentialDesign row = repository.findByBusinessIdAndSlot(businessId, slot).orElse(null);
        String path = row == null || row.getFilePath() == null ? "" : row.getFilePath().toLowerCase(Locale.ROOT);
        if (path.endsWith(".png")) return "image/png";
        if (path.endsWith(".jpg") || path.endsWith(".jpeg")) return "image/jpeg";
        return "application/octet-stream";
    }

    private void requireBusiness(Long businessId) {
        if (businessId == null || !businessRepository.existsById(businessId)) {
            throw new IllegalArgumentException("Empresa no encontrada.");
        }
    }

    private String readColor(Long businessId, String column, String fallback) {
        try {
            String value = jdbc.queryForObject(
                    "SELECT " + column + " FROM businesses WHERE id = ?",
                    String.class,
                    businessId
            );
            return normalizeColor(value, fallback);
        } catch (Exception e) {
            return fallback;
        }
    }

    private String normalizeColor(String value, String fallback) {
        String color = value == null ? "" : value.trim();
        if (color.matches("(?i)#[0-9a-f]{6}")) return color.toLowerCase(Locale.ROOT);
        return fallback;
    }

    private String defaultLayout(int slot) {
        if (slot == 2) return "BANDA";
        if (slot == 3) return "OSCURA";
        return "CORPORATIVA";
    }

    private String normalizeLayout(String layout) {
        String value = layout == null ? "" : layout.trim().toUpperCase(Locale.ROOT);
        if (value.equals("BANDA") || value.equals("OSCURA") || value.equals("CORPORATIVA")) return value;
        throw new IllegalArgumentException("El tipo de credencial debe ser Corporativa, Banda u Oscura.");
    }

    private void requireSlot(int slot) {
        if (slot < 1 || slot > SLOT_COUNT) {
            throw new IllegalArgumentException("El diseño debe ser del 1 al 5.");
        }
    }

    private String extensionOf(MultipartFile file) {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        boolean png = name.endsWith(".png") || type.contains("png");
        boolean jpg = name.endsWith(".jpg") || name.endsWith(".jpeg") || type.contains("jpeg") || type.contains("jpg");
        if (png && !type.contains("jpeg")) return ".png";
        if (jpg) return ".jpg";
        throw new IllegalArgumentException("Solo se acepta PNG o JPG.");
    }

    private void deleteQuiet(String path) {
        if (path == null || path.isBlank()) return;
        try {
            storageService.delete(path);
        } catch (Exception ignored) {
            // El archivo anterior puede no existir.
        }
    }

    private Map<String, Object> toSlot(int slot, BusinessCredentialDesign row) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("slot", slot);
        boolean hasImage = row != null && row.getFilePath() != null && !row.getFilePath().isBlank();
        item.put("hasImage", hasImage);
        item.put("active", row != null && row.isActive() && hasImage);
        item.put("layout", row == null || row.getLayout() == null || row.getLayout().isBlank()
                ? defaultLayout(slot)
                : row.getLayout());
        item.put("placement", row == null ? null : row.getPlacement());
        item.put("updatedAt", row == null ? null : row.getUpdatedAt());
        return item;
    }
}
