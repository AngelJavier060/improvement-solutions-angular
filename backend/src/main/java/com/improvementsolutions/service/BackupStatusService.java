package com.improvementsolutions.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class BackupStatusService {

    private static final Duration SERVER_STALE = Duration.ofHours(72);
    private static final Duration LOCAL_STALE = Duration.ofDays(8);

    private final ObjectMapper objectMapper;
    private final Path statusFile;

    public BackupStatusService(
            ObjectMapper objectMapper,
            @Value("${app.backup.status-file:/app/backup-status/backup-status.json}") String statusFilePath) {
        this.objectMapper = objectMapper;
        this.statusFile = Path.of(statusFilePath);
    }

    public Map<String, Object> getStatusForAdmin() {
        Map<String, Object> data = readStatus();
        Map<String, Object> out = new HashMap<>();
        out.put("serverDatabase", data.getOrDefault("serverDatabase", Map.of()));
        out.put("serverFiles", data.getOrDefault("serverFiles", Map.of()));
        out.put("localCopy", data.getOrDefault("localCopy", Map.of()));
        out.put("updatedAt", data.get("updatedAt"));

        List<Map<String, String>> alerts = buildAlerts(data);
        out.put("alerts", alerts);
        out.put("overallOk", alerts.stream().noneMatch(a -> "danger".equals(a.get("level"))));
        return out;
    }

    public void recordLocalReport(boolean success, String message, String dbFile, String filesFile, boolean pendingAlert) {
        Map<String, Object> data = readStatus();
        Map<String, Object> local = new HashMap<>();
        local.put("ok", success);
        local.put("at", Instant.now().toString());
        local.put("message", message != null ? message : "");
        if (dbFile != null && !dbFile.isBlank()) {
            local.put("dbFile", dbFile);
        }
        if (filesFile != null && !filesFile.isBlank()) {
            local.put("filesFile", filesFile);
        }
        local.put("pendingAlert", pendingAlert);
        data.put("localCopy", local);
        data.put("updatedAt", Instant.now().toString());
        writeStatus(data);
    }

    private List<Map<String, String>> buildAlerts(Map<String, Object> data) {
        List<Map<String, String>> alerts = new ArrayList<>();

        @SuppressWarnings("unchecked")
        Map<String, Object> db = (Map<String, Object>) data.getOrDefault("serverDatabase", Map.of());
        @SuppressWarnings("unchecked")
        Map<String, Object> files = (Map<String, Object>) data.getOrDefault("serverFiles", Map.of());
        @SuppressWarnings("unchecked")
        Map<String, Object> local = (Map<String, Object>) data.getOrDefault("localCopy", Map.of());

        addSectionAlert(alerts, db, "Servidor (base de datos)", SERVER_STALE);
        addSectionAlert(alerts, files, "Servidor (archivos PDF/fotos)", SERVER_STALE);
        addLocalAlert(alerts, local);

        if (alerts.isEmpty()) {
            Map<String, String> ok = new HashMap<>();
            ok.put("level", "success");
            ok.put("text", "Respaldos al día: servidor y copia local reportada correctamente.");
            alerts.add(ok);
        }
        return alerts;
    }

    private void addSectionAlert(List<Map<String, String>> alerts, Map<String, Object> section, String label, Duration staleAfter) {
        boolean ok = Boolean.TRUE.equals(section.get("ok"));
        String at = stringVal(section.get("at"));
        String msg = stringVal(section.get("message"));

        if (section.isEmpty() || at.isEmpty()) {
            Map<String, String> a = new HashMap<>();
            a.put("level", "danger");
            a.put("text", label + ": sin registro de respaldo en el servidor.");
            alerts.add(a);
            return;
        }

        Instant when = parseInstant(at);
        boolean stale = when != null && Duration.between(when, Instant.now()).compareTo(staleAfter) > 0;

        if (!ok) {
            Map<String, String> a = new HashMap<>();
            a.put("level", "danger");
            a.put("text", label + ": último intento fallido o omitido. " + msg);
            alerts.add(a);
            return;
        }

        if (stale) {
            Map<String, String> a = new HashMap<>();
            a.put("level", "warning");
            a.put("text", label + ": el último respaldo exitoso es antiguo (" + formatWhen(when) + ").");
            alerts.add(a);
            return;
        }

        Map<String, String> a = new HashMap<>();
        a.put("level", "success");
        a.put("text", label + ": copia satisfactoria (" + formatWhen(when) + ").");
        alerts.add(a);
    }

    private void addLocalAlert(List<Map<String, String>> alerts, Map<String, Object> local) {
        if (Boolean.TRUE.equals(local.get("pendingAlert"))) {
            Map<String, String> a = new HashMap<>();
            a.put("level", "danger");
            a.put("text", "Copia en su PC: no se ejecutó el viernes programado (equipo apagado o sin sesión). Ejecute traer-copia.ps1.");
            alerts.add(a);
            return;
        }

        boolean ok = Boolean.TRUE.equals(local.get("ok"));
        String at = stringVal(local.get("at"));
        String msg = stringVal(local.get("message"));

        if (at.isEmpty()) {
            Map<String, String> a = new HashMap<>();
            a.put("level", "warning");
            a.put("text", "Copia en su PC: aún no se ha reportado ninguna copia local al sistema.");
            alerts.add(a);
            return;
        }

        Instant when = parseInstant(at);
        boolean stale = when != null && Duration.between(when, Instant.now()).compareTo(LOCAL_STALE) > 0;

        if (!ok) {
            Map<String, String> a = new HashMap<>();
            a.put("level", "danger");
            a.put("text", "Copia en su PC: " + (msg.isEmpty() ? "último intento fallido." : msg));
            alerts.add(a);
            return;
        }

        if (stale) {
            Map<String, String> a = new HashMap<>();
            a.put("level", "warning");
            a.put("text", "Copia en su PC: hace más de una semana sin copia local exitosa (" + formatWhen(when) + ").");
            alerts.add(a);
            return;
        }

        Map<String, String> a = new HashMap<>();
        a.put("level", "success");
        a.put("text", "Copia en su PC: " + (msg.isEmpty() ? "copia satisfactoria." : msg) + " (" + formatWhen(when) + ").");
        alerts.add(a);
    }

    private Map<String, Object> readStatus() {
        try {
            if (!Files.isRegularFile(statusFile)) {
                return new HashMap<>();
            }
            byte[] bytes = Files.readAllBytes(statusFile);
            if (bytes.length == 0) {
                return new HashMap<>();
            }
            return objectMapper.readValue(bytes, new TypeReference<>() {});
        } catch (IOException e) {
            return new HashMap<>();
        }
    }

    private void writeStatus(Map<String, Object> data) {
        try {
            Path parent = statusFile.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            byte[] bytes = objectMapper.writerWithDefaultPrettyPrinter().writeValueAsBytes(data);
            Files.write(statusFile, bytes, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException ignored) {
            // status file may be read-only in some environments
        }
    }

    private static String stringVal(Object v) {
        return v == null ? "" : String.valueOf(v);
    }

    private static Instant parseInstant(String at) {
        if (at == null || at.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(at);
        } catch (DateTimeParseException e) {
            try {
                return OffsetDateTime.parse(at).toInstant();
            } catch (DateTimeParseException e2) {
                return null;
            }
        }
    }

    private static String formatWhen(Instant when) {
        if (when == null) {
            return "fecha desconocida";
        }
        return when.toString();
    }
}