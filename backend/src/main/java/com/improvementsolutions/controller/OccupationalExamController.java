package com.improvementsolutions.controller;

import com.improvementsolutions.dto.OccupationalExamDto;
import com.improvementsolutions.service.OccupationalExamService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.Map;

@RestController
@RequestMapping("/api/occupational-exams")
@RequiredArgsConstructor
public class OccupationalExamController {

    private final OccupationalExamService examService;

    @GetMapping("/business/{ruc}/{id}/file")
    public ResponseEntity<?> file(@PathVariable String ruc, @PathVariable Long id) {
        try {
            var file = examService.file(ruc, id);
            String name = file.name().replace("\"", "");
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + name + "\"")
                    .body(file.resource());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @GetMapping("/business/{ruc}")
    public ResponseEntity<?> list(@PathVariable String ruc) {
        try {
            return ResponseEntity.ok(examService.list(ruc));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    @PostMapping(value = "/business/{ruc}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public ResponseEntity<?> create(@PathVariable String ruc,
                                    @RequestParam Long businessEmployeeId,
                                    @RequestParam String examType,
                                    @RequestParam(required = false) String title,
                                    @RequestParam(required = false) String detail,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate issueDate,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate,
                                    @RequestParam(value = "file", required = false) MultipartFile file) {
        try {
            return ResponseEntity.ok(examService.create(ruc, fromParts(businessEmployeeId, examType, title, detail, issueDate, expiryDate), file));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @PutMapping(value = "/business/{ruc}/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public ResponseEntity<?> update(@PathVariable String ruc,
                                    @PathVariable Long id,
                                    @RequestParam Long businessEmployeeId,
                                    @RequestParam String examType,
                                    @RequestParam(required = false) String title,
                                    @RequestParam(required = false) String detail,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate issueDate,
                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiryDate,
                                    @RequestParam(value = "file", required = false) MultipartFile file,
                                    @RequestParam(value = "clearFile", defaultValue = "false") boolean clearFile) {
        try {
            return ResponseEntity.ok(examService.update(ruc, id, fromParts(businessEmployeeId, examType, title, detail, issueDate, expiryDate), file, clearFile));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    @DeleteMapping("/business/{ruc}/{id}")
    @PreAuthorize("hasAnyRole('ADMIN','SUPER_ADMIN')")
    public ResponseEntity<?> delete(@PathVariable String ruc, @PathVariable Long id) {
        try {
            examService.delete(ruc, id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("message", e.getMessage()));
        }
    }

    private OccupationalExamDto fromParts(Long businessEmployeeId,
                                          String examType,
                                          String title,
                                          String detail,
                                          LocalDate issueDate,
                                          LocalDate expiryDate) {
        OccupationalExamDto dto = new OccupationalExamDto();
        dto.setBusinessEmployeeId(businessEmployeeId);
        dto.setExamType(examType);
        dto.setTitle(title);
        dto.setDetail(detail);
        dto.setIssueDate(issueDate);
        dto.setExpiryDate(expiryDate);
        return dto;
    }
}
