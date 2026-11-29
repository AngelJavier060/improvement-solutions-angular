package com.improvementsolutions.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate ddl-auto=update no convierte un varchar(255) ya creado a TEXT.
 * Sin este paso, crear o asignar una matriz con descripción larga responde 409.
 */
@Component
@Order(12)
@RequiredArgsConstructor
@Slf4j
public class ObligationMatrixTextSchemaGuard implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(String... args) {
        toText("obligation_matrices", "legal_compliance");
        toText("obligation_matrices", "legal_regulation");
        toText("obligation_matrices", "description");
        toText("obligation_matrices", "name");
        toText("business_obligation_matrices", "name");
        toText("business_obligation_matrices", "description");
        toText("business_obligation_matrices", "observations");
        toText("business_obligation_matrix_versions", "name");
        toText("business_obligation_matrix_versions", "description");
        toText("business_obligation_matrix_versions", "observations");
        toText("businesses", "description");
        addProgressPercent();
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
            log.info("[ObligationText] {}.{} ampliada a text (era {})", table, column, type);
        } catch (EmptyResultDataAccessException ignored) {
            // La columna todavía no existe en esta base.
        } catch (Exception e) {
            log.warn("[ObligationText] No se pudo ampliar {}.{}: {}", table, column, e.getMessage());
        }
    }

    private void addProgressPercent() {
        try {
            jdbc.execute("ALTER TABLE business_obligation_matrices ADD COLUMN IF NOT EXISTS progress_percent integer");
        } catch (Exception e) {
            log.warn("[ObligationText] No se pudo asegurar progress_percent: {}", e.getMessage());
        }
    }
}
