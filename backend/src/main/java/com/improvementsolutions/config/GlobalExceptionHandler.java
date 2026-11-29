package com.improvementsolutions.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.server.ResponseStatusException;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.HashMap;
import java.util.Map;
import java.io.IOException;

/**
 * Maps common persistence constraint violations to 409 Conflict, so the frontend
 * can handle them gracefully instead of receiving 500.
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private ResponseEntity<Map<String, Object>> conflict(String title, String message, String code) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("message", message);
        body.put("code", code);
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    private ResponseEntity<Map<String, Object>> conflictWithDetails(String title, String message, String code, Throwable ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", title);
        body.put("message", message);
        body.put("code", code);
        Throwable root = getRootCause(ex);
        if (root != null) {
            body.put("rootMessage", root.getMessage());
            // Intentar exponer nombre del constraint y SQLState cuando sea posible
            if (root instanceof java.sql.SQLIntegrityConstraintViolationException sqlEx) {
                body.put("sqlState", sqlEx.getSQLState());
                body.put("errorCode", sqlEx.getErrorCode());
            }
            if (root instanceof org.hibernate.exception.ConstraintViolationException hEx) {
                if (hEx.getConstraintName() != null) body.put("constraint", hEx.getConstraintName());
                if (hEx.getSQLException() != null) {
                    body.put("sqlState", hEx.getSQLException().getSQLState());
                    body.put("errorCode", hEx.getSQLException().getErrorCode());
                }
            }
        }
        return ResponseEntity.status(HttpStatus.CONFLICT).body(body);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<?> handleDataIntegrity(DataIntegrityViolationException ex) {
        Throwable root = getRootCause(ex);
        // Log detallado para diagnóstico
        log.error("[DataIntegrity] Violación de integridad: {} | Causa raíz: {} | Mensaje raíz: {}",
                ex.getMessage(),
                root != null ? root.getClass().getSimpleName() : "null",
                root != null ? root.getMessage() : "null");

        String userMessage = "La operación viola una restricción de integridad en la base de datos.";
        if (root != null && root.getMessage() != null) {
            String rootMsg = root.getMessage().toLowerCase();
            if (rootMsg.contains("demasiado largo") || rootMsg.contains("value too long") || rootMsg.contains("character varying")) {
                userMessage = "El texto supera el límite de 255 caracteres que todavía tiene esa columna en la base. Vuelve a desplegar el backend: al arrancar amplía esas columnas y podrás guardar de nuevo.";
            } else if (rootMsg.contains("unique") || rootMsg.contains("duplicate")) {
                userMessage = "Ya existe un registro con los mismos datos únicos. Verifique que no haya duplicados.";
            } else if (rootMsg.contains("not-null") || rootMsg.contains("null value") || rootMsg.contains("not null")) {
                userMessage = "Uno o más campos obligatorios están vacíos. Verifique los datos enviados.";
            } else if (rootMsg.contains("foreign key") || rootMsg.contains("referenced")) {
                userMessage = "El registro está referenciado por otros datos y no puede ser modificado o eliminado.";
            } else if (rootMsg.contains("entry_type_check") || (rootMsg.contains("check") && rootMsg.contains("entry_type"))) {
                userMessage = "El tipo de entrada no es válido para la base de datos. Reinicie el backend o contacte soporte (restricción antigua de tipos).";
            } else if (rootMsg.contains("check")) {
                userMessage = "Uno de los valores no cumple una regla de la base de datos. Revise tipo de entrada y demás campos.";
            }
        }

        return conflictWithDetails(
            "No se puede completar la operación",
            userMessage,
            "DATA_INTEGRITY_CONFLICT",
            ex);
    }

    @ExceptionHandler(org.hibernate.exception.ConstraintViolationException.class)
    public ResponseEntity<?> handleHibernateConstraint(org.hibernate.exception.ConstraintViolationException ex) {
        return conflictWithDetails(
            "No se puede completar la operación",
            "La operación viola una restricción de integridad (Hibernate).",
            "CONSTRAINT_VIOLATION",
            ex);
    }

    @ExceptionHandler(jakarta.validation.ConstraintViolationException.class)
    public ResponseEntity<?> handleJakartaConstraint(jakarta.validation.ConstraintViolationException ex) {
        return conflict(
            "Datos inválidos",
            "Hay uno o más campos con valores inválidos.",
            "VALIDATION_ERROR");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<?> handleIllegalArgument(IllegalArgumentException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Solicitud inválida");
        body.put("message", ex.getMessage() != null ? ex.getMessage() : "Datos inválidos");
        body.put("code", "BAD_REQUEST");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<?> handleAccessDenied(org.springframework.security.access.AccessDeniedException ex) {
        log.warn("Acceso denegado: {}", ex.getMessage());
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Acceso denegado");
        body.put("message", "No tiene permisos para realizar esta acción.");
        body.put("code", "ACCESS_DENIED");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(body);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<?> handleMaxUpload(MaxUploadSizeExceededException ex) {
        Map<String, Object> body = new HashMap<>();
        body.put("title", "Archivo demasiado grande");
        body.put("message", "El archivo excede el límite permitido (80 MB).");
        body.put("code", "UPLOAD_TOO_LARGE");
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(body);
    }

    /**
     * Propaga el código HTTP y el mensaje de {@link ResponseStatusException}
     * (p. ej. 409 al crear gerencia con conductor que ya tiene viaje abierto).
     * Sin este manejador, cae en {@link #handleAny(Exception)} y el cliente recibe 500.
     */
    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, Object>> handleResponseStatus(ResponseStatusException ex) {
        int code = ex.getStatusCode().value();
        HttpStatus status = HttpStatus.resolve(code);
        if (status == null) {
            status = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        String reason = ex.getReason();
        String message = reason != null && !reason.isBlank() ? reason : status.getReasonPhrase();

        Map<String, Object> body = new HashMap<>();
        body.put("title", responseStatusTitle(status));
        body.put("message", message);
        body.put("code", status.name());

        if (status.is4xxClientError()) {
            log.warn("[ResponseStatus] {} - {}", status.value(), message);
        } else {
            log.error("[ResponseStatus] {} - {}", status.value(), message);
        }
        return ResponseEntity.status(status).body(body);
    }

    private static String responseStatusTitle(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> "Datos inválidos";
            case CONFLICT -> "Conflicto";
            case NOT_FOUND -> "No encontrado";
            case FORBIDDEN -> "Acceso denegado";
            case UNAUTHORIZED -> "No autorizado";
            default -> status.is4xxClientError() ? "Solicitud no procesada" : "Error";
        };
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<?> handleMultipart(MultipartException ex) {
        Map<String, Object> body = new HashMap<>();
        String msg = ex.getMessage() != null ? ex.getMessage() : "";
        // Algunos servidores envuelven el exceso de tamaño en MultipartException
        if (msg.toLowerCase().contains("size") || msg.toLowerCase().contains("exceed")) {
            body.put("title", "Archivo demasiado grande");
            body.put("message", "El archivo excede el límite permitido (80 MB).");
            body.put("code", "UPLOAD_TOO_LARGE");
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(body);
        }
        body.put("title", "Error al procesar el archivo");
        body.put("message", "No se pudo procesar el contenido enviado. Verifique que sea un archivo válido.");
        body.put("code", "MULTIPART_ERROR");
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(body);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> handleAny(Exception ex) {
        StringWriter sw = new StringWriter();
        ex.printStackTrace(new PrintWriter(sw));
        log.error("Unhandled exception\n{}", sw.toString());

        Map<String, Object> body = new HashMap<>();
        body.put("title", "Error interno");
        body.put("message", "Ocurrió un error interno en el servidor.");
        body.put("code", "INTERNAL_SERVER_ERROR");
        body.put("exception", ex.getClass().getName());
        Throwable root = getRootCause(ex);
        if (root != null && root.getMessage() != null) {
            body.put("rootMessage", root.getMessage());
        }
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    }

    // @ExceptionHandler(IOException.class)
    // public ResponseEntity<?> handleIO(IOException ex) {
    //     Map<String, Object> body = new HashMap<>();
    //     body.put("title", "Error de almacenamiento");
    //     body.put("message", "No se pudo escribir el archivo en el almacenamiento. Verifique permisos y espacio en disco.");
    //     body.put("code", "STORAGE_WRITE_ERROR");
    //     return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(body);
    // }

    private Throwable getRootCause(Throwable t) {
        Throwable result = t;
        while (result.getCause() != null && result.getCause() != result) {
            result = result.getCause();
        }
        return result;
    }
}
