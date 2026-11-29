package com.improvementsolutions.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * El historial copia nombre y descripción de la matriz.
 * Esas columnas nacieron como varchar(255) y Hibernate no las amplía.
 */
@Component
@Order(13)
@RequiredArgsConstructor
@Slf4j
public class ObligationMatrixVersionTextSchemaGuard implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(String... args) {
        toText("business_obligation_matrix_versions", "name");
        toText("business_obligation_matrix_versions", "description");
        toText("business_obligation_matrix_versions", "observations");
        toText("business_obligation_matrices", "name");
        toText("business_obligation_matrices", "description");
        toText("business_obligation_matrices", "observations");
    }

    private void toText(String table, String column) {
        try {
            String type = jdbc.queryForObject(
                    "SELECT data_type FROM information_schema.columns "
                            + "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?",
                    String.class, table, column);
            if (type == null || "text".equalsIgnoreCase(type)) {
                return;
            }
            jdbc.execute("ALTER TABLE " + table + " ALTER COLUMN " + column + " TYPE text");
            log.info("[ObligationVersionText] {}.{} ampliada a text (era {})", table, column, type);
        } catch (EmptyResultDataAccessException ignored) {
            // La columna todavía no existe.
        } catch (Exception e) {
            log.warn("[ObligationVersionText] No se pudo ampliar {}.{}: {}", table, column, e.getMessage());
        }
    }
}
