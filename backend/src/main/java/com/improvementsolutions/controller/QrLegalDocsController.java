package com.improvementsolutions.controller;

import com.improvementsolutions.model.Business;
import com.improvementsolutions.repository.BusinessRepository;
import com.improvementsolutions.service.QrLegalDocsTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.security.SecureRandom;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/qr/legal-docs")
@RequiredArgsConstructor
public class QrLegalDocsController {

    private static final char[] CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ".toCharArray();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final QrLegalDocsTokenService tokenService;
    private final BusinessRepository businessRepository;

    @PostMapping("/code")
    public ResponseEntity<Map<String, Object>> ensureCode(
            @RequestBody Map<String, Object> body,
            Authentication authentication
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(401).build();
        }
        String ruc = body != null ? String.valueOf(body.getOrDefault("ruc", "")).trim() : "";
        if (ruc.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }
        Business business = businessRepository.findByRuc(ruc).orElse(null);
        if (business == null) {
            return ResponseEntity.notFound().build();
        }
        String code = ensurePublicCode(business);
        Map<String, Object> res = new HashMap<>();
        res.put("code", code);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/token")
    public ResponseEntity<Map<String, Object>> issueToken(
            @RequestBody Map<String, Object> body,
            Authentication authentication
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(401).build();
        }

        String ruc = body != null ? String.valueOf(body.getOrDefault("ruc", "")).trim() : "";
        if (ruc.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        Business business = businessRepository.findByRuc(ruc).orElse(null);
        int version = business != null && business.getQrLegalDocsTokenVersion() != null
                ? business.getQrLegalDocsTokenVersion()
                : 0;
        String token = tokenService.generateToken(ruc, version);
        Map<String, Object> res = new HashMap<>();
        res.put("token", token);
        res.put("version", version);
        return ResponseEntity.ok(res);
    }

    @PostMapping("/rotate")
    public ResponseEntity<Map<String, Object>> rotate(
            @RequestBody Map<String, Object> body,
            Authentication authentication
    ) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(401).build();
        }
        String ruc = body != null ? String.valueOf(body.getOrDefault("ruc", "")).trim() : "";
        if (ruc.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        Business business = businessRepository.findByRuc(ruc)
                .orElseThrow(() -> new RuntimeException("Empresa no encontrada"));
        int current = business.getQrLegalDocsTokenVersion() != null ? business.getQrLegalDocsTokenVersion() : 0;
        int next = current + 1;
        business.setQrLegalDocsTokenVersion(next);
        business.setQrPublicCode(null);
        businessRepository.save(business);
        String code = ensurePublicCode(business);

        String token = tokenService.generateToken(ruc, next);
        Map<String, Object> res = new HashMap<>();
        res.put("version", next);
        res.put("token", token);
        res.put("code", code);
        return ResponseEntity.ok(res);
    }

    private String ensurePublicCode(Business business) {
        String existing = business.getQrPublicCode();
        if (existing != null && existing.length() >= 6) {
            return existing;
        }
        String code;
        do {
            code = randomCode();
        } while (businessRepository.findByQrPublicCode(code).isPresent());
        business.setQrPublicCode(code);
        businessRepository.save(business);
        return code;
    }

    private String randomCode() {
        char[] out = new char[8];
        for (int i = 0; i < out.length; i++) {
            out[i] = CODE_ALPHABET[RANDOM.nextInt(CODE_ALPHABET.length)];
        }
        return new String(out);
    }
}
