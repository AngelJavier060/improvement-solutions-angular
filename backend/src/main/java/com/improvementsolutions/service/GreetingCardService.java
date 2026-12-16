package com.improvementsolutions.service;

import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.storage.StorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class GreetingCardService {

    private static final String DIRECTORY = "greeting-cards";
    private static final long MAX_BYTES = 8L * 1024 * 1024;

    private final BusinessRepository businessRepository;
    private final StorageService storageService;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactionManager;
    private volatile boolean schemaReady;

    public void ensureColumns() {
        if (schemaReady) return;
        synchronized (this) {
            if (schemaReady) return;
            TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            tx.executeWithoutResult(status -> {
                if (!columnExists("businesses", "anniversary_greeting_enabled")) {
                    jdbc.execute("ALTER TABLE businesses ADD COLUMN anniversary_greeting_enabled BOOLEAN DEFAULT FALSE");
                }
                if (!tableExists("business_greeting_cards")) {
                    jdbc.execute(
                            "CREATE TABLE business_greeting_cards (" +
                                    " id BIGSERIAL PRIMARY KEY," +
                                    " business_id BIGINT NOT NULL," +
                                    " kind VARCHAR(20) NOT NULL," +
                                    " slot INT NOT NULL," +
                                    " file_path VARCHAR(255)," +
                                    " placement TEXT," +
                                    " active BOOLEAN NOT NULL DEFAULT FALSE," +
                                    " CONSTRAINT uk_greeting_card UNIQUE (business_id, kind, slot)" +
                                    ")"
                    );
                }
            });
            schemaReady = true;
        }
    }

    private boolean columnExists(String table, String column) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.columns WHERE table_schema = 'public' AND table_name = ? AND column_name = ?)",
                Boolean.class,
                table,
                column
        );
        return Boolean.TRUE.equals(exists);
    }

    private boolean tableExists(String table) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.tables WHERE table_schema = 'public' AND table_name = ?)",
                Boolean.class,
                table
        );
        return Boolean.TRUE.equals(exists);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long businessId) {
        requireBusiness(businessId);
        ensureColumns();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("birthday", pack(businessId, "birthday"));
        body.put("anniversary", pack(businessId, "anniversary"));
        return body;
    }

    @Transactional
    public Map<String, Object> upload(Long businessId, String kind, int slot, MultipartFile file) {
        requireBusiness(businessId);
        requireKind(kind);
        requireSlot(slot);
        ensureColumns();
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Selecciona una imagen PNG o JPG.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("La imagen supera 8 MB.");
        }
        String filename = "biz-" + businessId + "-" + kind + "-s" + slot + "-" + UUID.randomUUID() + extensionOf(file);
        String stored;
        try {
            stored = storageService.store(DIRECTORY, file, filename);
        } catch (Exception e) {
            throw new IllegalArgumentException("No se pudo guardar la imagen.");
        }
        Map<String, Object> current = find(businessId, kind, slot);
        String previous = current == null ? null : string(current.get("file_path"));
        boolean anyActive = rows(businessId, kind).stream().anyMatch(row -> bool(row.get("active")) && string(row.get("file_path")) != null);
        if (current == null) {
            jdbc.update(
                    "INSERT INTO business_greeting_cards (business_id, kind, slot, file_path, active) VALUES (?,?,?,?,?)",
                    businessId, kind, slot, stored, !anyActive
            );
        } else {
            jdbc.update(
                    "UPDATE business_greeting_cards SET file_path = ?, active = ? WHERE business_id = ? AND kind = ? AND slot = ?",
                    stored, bool(current.get("active")) || !anyActive, businessId, kind, slot
            );
        }
        deleteQuiet(previous);
        return pack(businessId, kind);
    }

    @Transactional
    public Map<String, Object> savePlacement(Long businessId, String kind, int slot, String json) {
        requireBusiness(businessId);
        requireKind(kind);
        requireSlot(slot);
        ensureColumns();
        if (json == null || json.length() > 20000 || !json.trim().startsWith("[")) {
            throw new IllegalArgumentException("La distribución de la plantilla no es válida.");
        }
        Map<String, Object> current = find(businessId, kind, slot);
        if (current == null) {
            jdbc.update(
                    "INSERT INTO business_greeting_cards (business_id, kind, slot, placement, active) VALUES (?,?,?,?,FALSE)",
                    businessId, kind, slot, json
            );
        } else {
            jdbc.update(
                    "UPDATE business_greeting_cards SET placement = ? WHERE business_id = ? AND kind = ? AND slot = ?",
                    json, businessId, kind, slot
            );
        }
        return pack(businessId, kind);
    }

    @Transactional
    public Map<String, Object> activate(Long businessId, String kind, int slot) {
        requireBusiness(businessId);
        requireKind(kind);
        requireSlot(slot);
        ensureColumns();
        Map<String, Object> current = find(businessId, kind, slot);
        if (current == null || string(current.get("file_path")) == null) {
            throw new IllegalArgumentException("Ese diseño todavía no tiene imagen.");
        }
        jdbc.update("UPDATE business_greeting_cards SET active = FALSE WHERE business_id = ? AND kind = ?", businessId, kind);
        jdbc.update("UPDATE business_greeting_cards SET active = TRUE WHERE business_id = ? AND kind = ? AND slot = ?", businessId, kind, slot);
        return pack(businessId, kind);
    }

    @Transactional
    public Map<String, Object> setAnniversaryEnabled(Long businessId, boolean enabled) {
        requireBusiness(businessId);
        ensureColumns();
        jdbc.update("UPDATE businesses SET anniversary_greeting_enabled = ? WHERE id = ?", enabled, businessId);
        return pack(businessId, "anniversary");
    }

    public Resource loadFile(Long businessId, String kind, int slot) {
        ensureColumns();
        Map<String, Object> row = find(businessId, kind, slot);
        String path = row == null ? null : string(row.get("file_path"));
        if (path == null) throw new IllegalArgumentException("Todavía no hay fondo.");
        return storageService.loadAsResource(path);
    }

    public String placement(Long businessId, String kind) {
        Map<String, Object> row = activeRow(businessId, kind);
        return row == null ? null : string(row.get("placement"));
    }

    public String filePath(Long businessId, String kind) {
        Map<String, Object> row = activeRow(businessId, kind);
        return row == null ? null : string(row.get("file_path"));
    }

    public Resource loadActiveFile(Long businessId, String kind) {
        String path = filePath(businessId, kind);
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Todavía no hay fondo.");
        }
        return storageService.loadAsResource(path);
    }

    public boolean anniversaryEnabled(Long businessId) {
        ensureColumns();
        try {
            Boolean value = jdbc.queryForObject(
                    "SELECT anniversary_greeting_enabled FROM businesses WHERE id = ?",
                    Boolean.class,
                    businessId
            );
            return Boolean.TRUE.equals(value);
        } catch (Exception e) {
            return false;
        }
    }

    private Map<String, Object> pack(Long businessId, String kind) {
        List<Map<String, Object>> slots = new ArrayList<>();
        for (int slot = 1; slot <= 2; slot++) {
            Map<String, Object> row = find(businessId, kind, slot);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("slot", slot);
            String file = row == null ? null : string(row.get("file_path"));
            item.put("hasImage", file != null && !file.isBlank());
            item.put("placement", row == null ? null : string(row.get("placement")));
            item.put("active", row != null && bool(row.get("active")) && file != null);
            slots.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("slots", slots);
        if ("anniversary".equals(kind)) body.put("enabled", anniversaryEnabled(businessId));
        return body;
    }

    private Map<String, Object> activeRow(Long businessId, String kind) {
        ensureColumns();
        List<Map<String, Object>> list = rows(businessId, kind);
        for (Map<String, Object> row : list) {
            if (bool(row.get("active")) && string(row.get("file_path")) != null) return row;
        }
        for (Map<String, Object> row : list) {
            if (string(row.get("file_path")) != null || string(row.get("placement")) != null) return row;
        }
        return null;
    }

    private List<Map<String, Object>> rows(Long businessId, String kind) {
        return jdbc.queryForList(
                "SELECT slot, file_path, placement, active FROM business_greeting_cards WHERE business_id = ? AND kind = ? ORDER BY slot",
                businessId, kind
        );
    }

    private Map<String, Object> find(Long businessId, String kind, int slot) {
        List<Map<String, Object>> list = jdbc.queryForList(
                "SELECT slot, file_path, placement, active FROM business_greeting_cards WHERE business_id = ? AND kind = ? AND slot = ?",
                businessId, kind, slot
        );
        return list.isEmpty() ? null : list.get(0);
    }

    private void requireBusiness(Long businessId) {
        if (businessId == null || !businessRepository.existsById(businessId)) {
            throw new IllegalArgumentException("Empresa no encontrada.");
        }
    }

    private void requireKind(String kind) {
        if (!"birthday".equals(kind) && !"anniversary".equals(kind)) {
            throw new IllegalArgumentException("La felicitación debe ser cumpleaños o aniversario.");
        }
    }

    private void requireSlot(int slot) {
        if (slot < 1 || slot > 2) {
            throw new IllegalArgumentException("Solo hay dos diseños.");
        }
    }

    private String string(Object value) {
        if (value == null) return null;
        String text = String.valueOf(value);
        return text.isBlank() ? null : text;
    }

    private boolean bool(Object value) {
        if (value instanceof Boolean b) return b;
        return value != null && ("t".equalsIgnoreCase(String.valueOf(value)) || "true".equalsIgnoreCase(String.valueOf(value)) || "1".equals(String.valueOf(value)));
    }

    private String extensionOf(MultipartFile file) {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        String type = file.getContentType() == null ? "" : file.getContentType().toLowerCase(Locale.ROOT);
        if (name.endsWith(".png") || type.contains("png")) return ".png";
        if (name.endsWith(".jpg") || name.endsWith(".jpeg") || type.contains("jpeg")) return ".jpg";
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
}
