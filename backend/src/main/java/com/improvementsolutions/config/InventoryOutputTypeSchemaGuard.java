package com.improvementsolutions.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Catálogo inventory_output_types + join business_inventory_output_type
 * y libera CHECK antiguo de inventory_outputs.output_type.
 */
@Component
@Order(70)
@RequiredArgsConstructor
@Slf4j
public class InventoryOutputTypeSchemaGuard implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(String... args) {
        ensureCatalogTable();
        ensureUniqueNameIndex();
        seedIfEmpty();
        ensureBusinessJoin();
        relaxInventoryOutputsOutputTypeColumn();
        ensureOutputNumberUniquePerBusiness();
    }

    private void ensureCatalogTable() {
        try {
            if (Boolean.TRUE.equals(tableExists("inventory_output_types"))) {
                return;
            }
            jdbc.execute("""
                CREATE TABLE inventory_output_types (
                    id          BIGSERIAL PRIMARY KEY,
                    name        VARCHAR(80)  NOT NULL,
                    description VARCHAR(255),
                    active      BOOLEAN      NOT NULL DEFAULT TRUE,
                    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
                    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
            log.info("[InventoryOutputTypeSchemaGuard] Tabla inventory_output_types creada.");
        } catch (Exception e) {
            log.warn("[InventoryOutputTypeSchemaGuard] ensureCatalogTable: {}", e.getMessage());
        }
    }

    private void ensureUniqueNameIndex() {
        try {
            jdbc.execute("CREATE UNIQUE INDEX IF NOT EXISTS uk_inventory_output_types_name_ci ON inventory_output_types (LOWER(TRIM(name)))");
        } catch (Exception e) {
            log.warn("[InventoryOutputTypeSchemaGuard] uk name: {}", e.getMessage());
        }
    }

    private void seedIfEmpty() {
        try {
            Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM inventory_output_types", Integer.class);
            if (count != null && count > 0) {
                return;
            }
            Object[][] rows = {
                    {"Entrega de EPP a trabajador", "Dotación / entrega de EPP al personal"},
                    {"Préstamo de herramienta", "Préstamo temporal de herramienta o equipo"},
                    {"Consumo de proyecto/área", "Consumo interno de un proyecto o área"},
                    {"Baja de productos", "Baja por daño, vencimiento u obsolescencia"},
                    {"Venta de producto", "Salida por venta a cliente"},
                    {"Descuento a trabajador (nómina)", "Cargo / descuento al trabajador en nómina"}
            };
            for (Object[] r : rows) {
                jdbc.update(
                        "INSERT INTO inventory_output_types (name, description, active) VALUES (?, ?, TRUE)",
                        r[0], r[1]
                );
            }
            log.info("[InventoryOutputTypeSchemaGuard] Seed de tipos de salida aplicado.");
        } catch (Exception e) {
            log.warn("[InventoryOutputTypeSchemaGuard] seedIfEmpty: {}", e.getMessage());
        }
    }

    private void ensureBusinessJoin() {
        try {
            if (Boolean.TRUE.equals(tableExists("business_inventory_output_type"))) {
                return;
            }
            jdbc.execute("""
                CREATE TABLE business_inventory_output_type (
                    business_id BIGINT NOT NULL REFERENCES businesses(id) ON DELETE CASCADE,
                    inventory_output_type_id BIGINT NOT NULL REFERENCES inventory_output_types(id) ON DELETE CASCADE,
                    PRIMARY KEY (business_id, inventory_output_type_id)
                )
                """);
            log.info("[InventoryOutputTypeSchemaGuard] Tabla business_inventory_output_type creada.");
        } catch (Exception e) {
            log.warn("[InventoryOutputTypeSchemaGuard] ensureBusinessJoin: {}", e.getMessage());
        }
    }

    private void relaxInventoryOutputsOutputTypeColumn() {
        try {
            if (!Boolean.TRUE.equals(tableExists("inventory_outputs"))) {
                return;
            }
            try {
                jdbc.query(
                        "SELECT c.conname FROM pg_constraint c " +
                                "JOIN pg_class t ON c.conrelid = t.oid " +
                                "WHERE t.relname = 'inventory_outputs' AND c.contype = 'c' " +
                                "AND pg_get_constraintdef(c.oid) ILIKE '%output_type%'",
                        (rs, rowNum) -> rs.getString(1)
                ).forEach(name -> {
                    try {
                        jdbc.execute("ALTER TABLE inventory_outputs DROP CONSTRAINT IF EXISTS " + name);
                        log.info("[InventoryOutputTypeSchemaGuard] CHECK eliminado: {}", name);
                    } catch (Exception ignore) {}
                });
            } catch (Exception ignore) {}

            if (!columnWideEnough("inventory_outputs", "output_type", 80)) {
                jdbc.execute("ALTER TABLE inventory_outputs ALTER COLUMN output_type TYPE VARCHAR(80)");
            }
            log.info("[InventoryOutputTypeSchemaGuard] output_type liberado de CHECK de enum.");
        } catch (Exception e) {
            log.warn("[InventoryOutputTypeSchemaGuard] relaxInventoryOutputsOutputTypeColumn: {}", e.getMessage());
        }
    }

    /**
     * El alta original dejó output_number UNIQUE en toda la tabla.
     * Dos empresas no pueden compartir SAL-2026-0001 y el alta responde 409.
     * Hibernate ddl-auto=update no quita ese índice; hay que soltarlo aquí.
     */
    private void ensureOutputNumberUniquePerBusiness() {
        try {
            if (!Boolean.TRUE.equals(tableExists("inventory_outputs"))) {
                return;
            }
            jdbc.query(
                    "SELECT c.conname FROM pg_constraint c " +
                            "JOIN pg_class t ON c.conrelid = t.oid " +
                            "WHERE t.relname = 'inventory_outputs' AND c.contype = 'u' " +
                            "AND pg_get_constraintdef(c.oid) ILIKE '%output_number%' " +
                            "AND pg_get_constraintdef(c.oid) NOT ILIKE '%business_id%'",
                    (rs, rowNum) -> rs.getString(1)
            ).forEach(name -> {
                if (name == null || !name.matches("[A-Za-z0-9_]+")) return;
                jdbc.execute("ALTER TABLE inventory_outputs DROP CONSTRAINT IF EXISTS " + name);
                log.info("[InventoryOutputTypeSchemaGuard] Unicidad global de output_number eliminada: {}", name);
            });
            jdbc.query(
                    "SELECT i.relname FROM pg_index ix " +
                            "JOIN pg_class t ON t.oid = ix.indrelid " +
                            "JOIN pg_class i ON i.oid = ix.indexrelid " +
                            "JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = ix.indkey[0] " +
                            "WHERE t.relname = 'inventory_outputs' AND ix.indisunique " +
                            "AND ix.indnkeyatts = 1 AND NOT ix.indisprimary AND a.attname = 'output_number'",
                    (rs, rowNum) -> rs.getString(1)
            ).forEach(name -> {
                if (name == null || !name.matches("[A-Za-z0-9_]+")) return;
                jdbc.execute("DROP INDEX IF EXISTS " + name);
                log.info("[InventoryOutputTypeSchemaGuard] Índice global de output_number eliminado: {}", name);
            });
            jdbc.execute("""
                    CREATE UNIQUE INDEX IF NOT EXISTS uk_inventory_outputs_business_number
                    ON inventory_outputs (business_id, output_number)
                    """);
        } catch (Exception e) {
            log.warn("[InventoryOutputTypeSchemaGuard] ensureOutputNumberUniquePerBusiness: {}", e.getMessage());
        }
    }

    private boolean columnWideEnough(String table, String column, int minLength) {
        Integer length = jdbc.queryForObject(
                "SELECT character_maximum_length FROM information_schema.columns " +
                        "WHERE table_schema = 'public' AND table_name = ? AND column_name = ?",
                Integer.class,
                table,
                column
        );
        return length != null && length >= minLength;
    }

    private Boolean tableExists(String table) {
        return jdbc.queryForObject(
                "SELECT EXISTS (" +
                        " SELECT 1 FROM information_schema.tables" +
                        " WHERE table_schema = 'public' AND table_name = ?" +
                        ")",
                Boolean.class,
                table
        );
    }
}
