package com.improvementsolutions.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(6)
@RequiredArgsConstructor
@Slf4j
public class BusinessCredentialDesignSchemaGuard implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(String... args) {
        try {
            jdbc.execute(
                    "CREATE TABLE IF NOT EXISTS business_credential_designs (" +
                            " id BIGSERIAL PRIMARY KEY," +
                            " business_id BIGINT NOT NULL REFERENCES businesses(id)," +
                            " slot INTEGER NOT NULL," +
                            " file_path VARCHAR(500)," +
                            " active BOOLEAN NOT NULL DEFAULT FALSE," +
                            " updated_at TIMESTAMP," +
                            " CONSTRAINT uk_business_credential_design_slot UNIQUE (business_id, slot)" +
                            ")"
            );
            jdbc.execute(
                    "CREATE INDEX IF NOT EXISTS idx_business_credential_design_biz " +
                            "ON business_credential_designs (business_id)"
            );
            ensureColumn("businesses", "credential_primary_color", "VARCHAR(20)");
            ensureColumn("businesses", "credential_accent_color", "VARCHAR(20)");
            ensureColumn("business_credential_designs", "layout", "VARCHAR(20)");
            ensureColumn("business_credential_designs", "placement", "TEXT");
            jdbc.execute(
                    "UPDATE business_credential_designs SET layout = CASE slot " +
                            "WHEN 2 THEN 'BANDA' WHEN 3 THEN 'OSCURA' ELSE 'CORPORATIVA' END " +
                            "WHERE layout IS NULL OR btrim(layout) = ''"
            );
            log.info("[CredentialDesign] Tabla business_credential_designs lista.");
        } catch (Exception e) {
            log.warn("[CredentialDesign] No se pudo asegurar el esquema: {}", e.getMessage());
        }
    }

    private void ensureColumn(String table, String column, String type) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM information_schema.columns " +
                        "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?)",
                Boolean.class,
                table,
                column
        );
        if (!Boolean.TRUE.equals(exists)) {
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }
}
