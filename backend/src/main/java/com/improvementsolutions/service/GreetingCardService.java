package com.improvementsolutions.service;

import com.improvementsolutions.model.Business;
import com.improvementsolutions.model.BusinessGreetingCard;
import com.improvementsolutions.repository.BusinessGreetingCardRepository;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.storage.StorageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
@Slf4j
public class GreetingCardService {

    private static final String DIRECTORY = "greeting-cards";
    private static final long MAX_BYTES = 8L * 1024 * 1024;

    private final BusinessGreetingCardRepository repository;
    private final BusinessRepository businessRepository;
    private final StorageService storageService;

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long businessId) {
        requireBusiness(businessId);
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
        BusinessGreetingCard row = repository.findByBusinessIdAndKindAndSlot(businessId, kind, slot)
                .orElseGet(BusinessGreetingCard::new);
        String previous = row.getFilePath();
        boolean anyActive = repository.findByBusinessIdAndKindOrderBySlotAsc(businessId, kind).stream()
                .anyMatch(item -> item.isActive() && item.getFilePath() != null && !item.getFilePath().isBlank());
        row.setBusinessId(businessId);
        row.setKind(kind);
        row.setSlot(slot);
        row.setFilePath(stored);
        row.setUpdatedAt(LocalDateTime.now());
        if (!anyActive) {
            row.setActive(true);
        }
        repository.save(row);
        deleteQuiet(previous);
        return pack(businessId, kind);
    }

    @Transactional
    public Map<String, Object> savePlacement(Long businessId, String kind, int slot, String json) {
        requireBusiness(businessId);
        requireKind(kind);
        requireSlot(slot);
        if (json == null || json.length() > 20000 || !json.trim().startsWith("[")) {
            throw new IllegalArgumentException("La distribución de la plantilla no es válida.");
        }
        BusinessGreetingCard row = repository.findByBusinessIdAndKindAndSlot(businessId, kind, slot)
                .orElseGet(BusinessGreetingCard::new);
        row.setBusinessId(businessId);
        row.setKind(kind);
        row.setSlot(slot);
        row.setPlacement(json);
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        return pack(businessId, kind);
    }

    @Transactional
    public Map<String, Object> activate(Long businessId, String kind, int slot) {
        requireBusiness(businessId);
        requireKind(kind);
        requireSlot(slot);
        BusinessGreetingCard row = repository.findByBusinessIdAndKindAndSlot(businessId, kind, slot)
                .orElseThrow(() -> new IllegalArgumentException("Ese diseño todavía no tiene imagen."));
        if (row.getFilePath() == null || row.getFilePath().isBlank()) {
            throw new IllegalArgumentException("Ese diseño todavía no tiene imagen.");
        }
        for (BusinessGreetingCard item : repository.findByBusinessIdAndKindOrderBySlotAsc(businessId, kind)) {
            item.setActive(item.getId() != null && item.getId().equals(row.getId()));
        }
        row.setActive(true);
        row.setUpdatedAt(LocalDateTime.now());
        repository.save(row);
        return pack(businessId, kind);
    }

    @Transactional
    public Map<String, Object> setAnniversaryEnabled(Long businessId, boolean enabled) {
        Business business = businessRepository.findById(businessId)
                .orElseThrow(() -> new IllegalArgumentException("Empresa no encontrada."));
        business.setAnniversaryGreetingEnabled(enabled);
        businessRepository.save(business);
        return pack(businessId, "anniversary");
    }

    @Transactional(readOnly = true)
    public Resource loadFile(Long businessId, String kind, int slot) {
        BusinessGreetingCard row = repository.findByBusinessIdAndKindAndSlot(businessId, kind, slot).orElse(null);
        String path = row == null ? null : row.getFilePath();
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Todavía no hay fondo.");
        }
        return storageService.loadAsResource(path);
    }

    @Transactional(readOnly = true)
    public String placement(Long businessId, String kind) {
        BusinessGreetingCard row = activeRow(businessId, kind);
        return row == null ? null : row.getPlacement();
    }

    @Transactional(readOnly = true)
    public String filePath(Long businessId, String kind) {
        BusinessGreetingCard row = activeRow(businessId, kind);
        return row == null ? null : row.getFilePath();
    }

    @Transactional(readOnly = true)
    public Resource loadActiveFile(Long businessId, String kind) {
        String path = filePath(businessId, kind);
        if (path == null || path.isBlank()) {
            throw new IllegalArgumentException("Todavía no hay fondo.");
        }
        return storageService.loadAsResource(path);
    }

    @Transactional(readOnly = true)
    public boolean anniversaryEnabled(Long businessId) {
        return businessRepository.findById(businessId)
                .map(business -> Boolean.TRUE.equals(business.getAnniversaryGreetingEnabled()))
                .orElse(false);
    }

    private Map<String, Object> pack(Long businessId, String kind) {
        Map<Integer, BusinessGreetingCard> bySlot = new LinkedHashMap<>();
        for (BusinessGreetingCard row : repository.findByBusinessIdAndKindOrderBySlotAsc(businessId, kind)) {
            bySlot.put(row.getSlot(), row);
        }
        List<Map<String, Object>> slots = new ArrayList<>();
        for (int slot = 1; slot <= 2; slot++) {
            slots.add(toSlot(slot, bySlot.get(slot)));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("slots", slots);
        if ("anniversary".equals(kind)) body.put("enabled", anniversaryEnabled(businessId));
        return body;
    }

    private Map<String, Object> toSlot(int slot, BusinessGreetingCard row) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("slot", slot);
        String file = row == null ? null : row.getFilePath();
        boolean hasImage = file != null && !file.isBlank();
        item.put("hasImage", hasImage);
        item.put("placement", row == null ? null : row.getPlacement());
        item.put("active", row != null && row.isActive() && hasImage);
        return item;
    }

    private BusinessGreetingCard activeRow(Long businessId, String kind) {
        List<BusinessGreetingCard> list = repository.findByBusinessIdAndKindOrderBySlotAsc(businessId, kind);
        for (BusinessGreetingCard row : list) {
            if (row.isActive() && row.getFilePath() != null && !row.getFilePath().isBlank()) return row;
        }
        for (BusinessGreetingCard row : list) {
            if ((row.getFilePath() != null && !row.getFilePath().isBlank()) || row.getPlacement() != null) return row;
        }
        return null;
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
