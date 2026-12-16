package com.improvementsolutions.controller;

import com.improvementsolutions.service.BusinessCredentialDesignService;
import com.improvementsolutions.storage.StorageException;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/businesses/{businessId}/credential-designs")
@RequiredArgsConstructor
public class BusinessCredentialDesignController {

    private final BusinessCredentialDesignService service;

    @GetMapping
    public ResponseEntity<?> list(@PathVariable Long businessId) {
        try {
            return ResponseEntity.ok(service.list(businessId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/colors")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> colors(@PathVariable Long businessId, @RequestBody Map<String, String> body) {
        try {
            String primary = body == null ? null : body.get("primaryColor");
            String accent = body == null ? null : body.get("accentColor");
            return ResponseEntity.ok(service.updateColors(businessId, primary, accent));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping("/{slot}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> upload(
            @PathVariable Long businessId,
            @PathVariable int slot,
            @RequestParam("file") MultipartFile file) {
        try {
            return ResponseEntity.ok(service.upload(businessId, slot, file));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{slot}/activate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> activate(@PathVariable Long businessId, @PathVariable int slot) {
        try {
            return ResponseEntity.ok(service.activate(businessId, slot));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{slot}/placement")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> placement(
            @PathVariable Long businessId,
            @PathVariable int slot,
            @RequestBody Map<String, String> body) {
        try {
            String json = body == null ? null : body.get("placement");
            return ResponseEntity.ok(service.savePlacement(businessId, slot, json));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{slot}/layout")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> layout(
            @PathVariable Long businessId,
            @PathVariable int slot,
            @RequestBody Map<String, String> body) {
        try {
            String layout = body == null ? null : body.get("layout");
            return ResponseEntity.ok(service.updateLayout(businessId, slot, layout));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/{slot}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<?> clear(@PathVariable Long businessId, @PathVariable int slot) {
        try {
            service.clear(businessId, slot);
            return ResponseEntity.ok(Map.of("message", "Diseño quitado."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/{slot}/file")
    public ResponseEntity<Resource> file(@PathVariable Long businessId, @PathVariable int slot) {
        try {
            Resource resource = service.loadFile(businessId, slot);
            String type = service.contentType(businessId, slot);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                    .contentType(MediaType.parseMediaType(type))
                    .body(resource);
        } catch (IllegalArgumentException | StorageException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
