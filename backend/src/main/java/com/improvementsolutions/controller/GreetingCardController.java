package com.improvementsolutions.controller;

import com.improvementsolutions.service.BirthdayGreetingNotificationService;
import com.improvementsolutions.service.GreetingCardService;
import com.improvementsolutions.storage.StorageException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@RequestMapping("/api/businesses/{businessId}/greeting-cards")
@RequiredArgsConstructor
public class GreetingCardController {

    private final GreetingCardService service;
    private final BirthdayGreetingNotificationService previews;

    @GetMapping
    public ResponseEntity<?> get(@PathVariable Long businessId) {
        try {
            return ResponseEntity.ok(service.get(businessId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{kind}/{slot}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> upload(
            @PathVariable Long businessId,
            @PathVariable String kind,
            @PathVariable int slot,
            @RequestParam("file") MultipartFile file) {
        try {
            return ResponseEntity.ok(service.upload(businessId, kind, slot, file));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{kind}/{slot}/placement")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> placement(
            @PathVariable Long businessId,
            @PathVariable String kind,
            @PathVariable int slot,
            @RequestBody Map<String, String> body) {
        try {
            String json = body == null ? null : body.get("placement");
            return ResponseEntity.ok(service.savePlacement(businessId, kind, slot, json));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{kind}/{slot}/activate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> activate(
            @PathVariable Long businessId,
            @PathVariable String kind,
            @PathVariable int slot) {
        try {
            return ResponseEntity.ok(service.activate(businessId, kind, slot));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/anniversary/enabled")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> anniversaryEnabled(
            @PathVariable Long businessId,
            @RequestBody Map<String, Object> body) {
        try {
            boolean enabled = body != null && Boolean.TRUE.equals(body.get("enabled"));
            return ResponseEntity.ok(service.setAnniversaryEnabled(businessId, enabled));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping(value = "/{kind}/preview", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<byte[]> previewDraft(
            @PathVariable Long businessId,
            @PathVariable String kind,
            @RequestBody(required = false) Map<String, Object> body) {
        String placement = body == null || body.get("placement") == null ? null : String.valueOf(body.get("placement"));
        Integer slot = null;
        if (body != null && body.get("slot") != null) {
            try {
                slot = Integer.valueOf(String.valueOf(body.get("slot")));
            } catch (NumberFormatException ignored) {
                slot = null;
            }
        }
        try {
            BirthdayGreetingNotificationService.CardView view = previews.preview(businessId, kind, null, placement, slot);
            return greetingPng(view);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping(value = "/{kind}/preview", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<byte[]> preview(
            @PathVariable Long businessId,
            @PathVariable String kind,
            @RequestParam(required = false) Long employeeId) {
        try {
            BirthdayGreetingNotificationService.CardView view = previews.preview(businessId, kind, employeeId);
            return greetingPng(view);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }

    @GetMapping("/{kind}/{slot}/file")
    public ResponseEntity<Resource> file(@PathVariable Long businessId, @PathVariable String kind, @PathVariable int slot) {
        try {
            Resource resource = service.loadFile(businessId, kind, slot);
            String path = resource.getFilename();
            String type = path != null && path.toLowerCase().endsWith(".png") ? "image/png" : "image/jpeg";
            return ResponseEntity.ok()
                    .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                    .contentType(MediaType.parseMediaType(type))
                    .body(resource);
        } catch (IllegalArgumentException | StorageException e) {
            return ResponseEntity.notFound().build();
        }
    }

    private ResponseEntity<byte[]> greetingPng(BirthdayGreetingNotificationService.CardView view) {
        if (view.png == null || view.png.length == 0) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .header("X-Greeting-Person", view.hasPerson ? "1" : "0")
                .header("X-Greeting-Borrowed", view.borrowed ? "1" : "0")
                .header("X-Greeting-Worker", header(view.workerEmail))
                .header("X-Greeting-Company", header(view.companyEmail))
                .header("X-Greeting-Subject", header(view.subject))
                .header("X-Greeting-Name", header(view.personName))
                .header("X-Greeting-Years", header(view.years))
                .contentType(MediaType.IMAGE_PNG)
                .body(view.png);
    }

    private String header(String value) {
        if (value == null || value.isBlank()) return "";
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
