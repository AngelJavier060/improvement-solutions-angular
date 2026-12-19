package com.improvementsolutions.controller;

import com.improvementsolutions.dto.EmployeeResumeDto;
import com.improvementsolutions.dto.EmployeeResumeItemDto;
import com.improvementsolutions.service.EmployeeResumeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/employee-resume")
@RequiredArgsConstructor
public class EmployeeResumeController {

    private final EmployeeResumeService resumeService;

    @GetMapping("/{businessEmployeeId}")
    public ResponseEntity<?> get(@PathVariable Long businessEmployeeId) {
        try {
            return ResponseEntity.ok(resumeService.get(businessEmployeeId));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping("/{businessEmployeeId}/profile")
    public ResponseEntity<?> saveProfile(@PathVariable Long businessEmployeeId, @RequestBody EmployeeResumeDto body) {
        try {
            return ResponseEntity.ok(resumeService.saveProfile(businessEmployeeId, body == null ? "" : body.getProfile()));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping(value = "/{businessEmployeeId}", consumes = "multipart/form-data")
    public ResponseEntity<?> create(@PathVariable Long businessEmployeeId,
                                    @RequestParam String section,
                                    @ModelAttribute EmployeeResumeItemDto body,
                                    @RequestParam(value = "file", required = false) MultipartFile file) {
        try {
            return ResponseEntity.ok(resumeService.create(businessEmployeeId, section, body, file));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping(value = "/items/{id}", consumes = "multipart/form-data")
    public ResponseEntity<?> update(@PathVariable Long id,
                                    @RequestParam(required = false) String section,
                                    @ModelAttribute EmployeeResumeItemDto body,
                                    @RequestParam(value = "file", required = false) MultipartFile file,
                                    @RequestParam(value = "clearFile", defaultValue = "false") boolean clearFile) {
        try {
            return ResponseEntity.ok(resumeService.update(id, section, body, file, clearFile));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/items/{id}")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        try {
            resumeService.delete(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }
}
