package com.improvementsolutions.controller;

import com.improvementsolutions.service.BackupStatusService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class BackupStatusController {

    private final BackupStatusService backupStatusService;
    private final String reportToken;

    public BackupStatusController(
            BackupStatusService backupStatusService,
            @Value("${app.backup.report-token:}") String reportToken) {
        this.backupStatusService = backupStatusService;
        this.reportToken = reportToken;
    }

    @GetMapping("/admin/backup/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> adminStatus() {
        return ResponseEntity.ok(backupStatusService.getStatusForAdmin());
    }

    @PostMapping("/backup/local-report")
    public ResponseEntity<Void> localReport(
            @RequestHeader(value = "X-Backup-Token", required = false) String token,
            @RequestBody Map<String, Object> body) {
        if (!StringUtils.hasText(reportToken) || !reportToken.equals(token)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        boolean success = Boolean.TRUE.equals(body.get("success"));
        String message = body.get("message") != null ? String.valueOf(body.get("message")) : "";
        String dbFile = body.get("dbFile") != null ? String.valueOf(body.get("dbFile")) : "";
        String filesFile = body.get("filesFile") != null ? String.valueOf(body.get("filesFile")) : "";
        boolean pendingAlert = Boolean.TRUE.equals(body.get("pendingAlert"));
        backupStatusService.recordLocalReport(success, message, dbFile, filesFile, pendingAlert);
        return ResponseEntity.ok().build();
    }
}