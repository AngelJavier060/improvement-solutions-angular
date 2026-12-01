package com.improvementsolutions.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(26)
@RequiredArgsConstructor
@Slf4j
public class ExpiryNotificationSchemaGuard implements CommandLineRunner {

    private final JdbcTemplate jdbc;

    @Override
    public void run(String... args) {
        try {
            Boolean colExists = jdbc.queryForObject(
                    "SELECT EXISTS (" +
                            " SELECT 1 FROM information_schema.columns" +
                            " WHERE table_schema = 'public'" +
                            "   AND table_name = 'businesses'" +
                            "   AND column_name = 'expiry_notification_config'" +
                            ")",
                    Boolean.class
            );
            if (!Boolean.TRUE.equals(colExists)) {
                jdbc.execute("ALTER TABLE businesses ADD COLUMN expiry_notification_config TEXT");
                log.info("[ExpiryNotificationGuard] Columna expiry_notification_config creada.");
            }

            Boolean tableExists = jdbc.queryForObject(
                    "SELECT EXISTS (" +
                            " SELECT 1 FROM information_schema.tables" +
                            " WHERE table_schema = 'public'" +
                            "   AND table_name = 'expiry_alert_sent'" +
                            ")",
                    Boolean.class
            );
            if (!Boolean.TRUE.equals(tableExists)) {
                jdbc.execute(
                        "CREATE TABLE expiry_alert_sent (" +
                                " id BIGSERIAL PRIMARY KEY," +
                                " business_id BIGINT NOT NULL REFERENCES businesses(id)," +
                                " source_type VARCHAR(40) NOT NULL," +
                                " source_id BIGINT NOT NULL," +
                                " threshold_days INTEGER NOT NULL," +
                                " expiry_date DATE," +
                                " sent_at TIMESTAMP," +
                                " CONSTRAINT uk_expiry_alert_sent UNIQUE (business_id, source_type, source_id, threshold_days)" +
                                ")"
                );
                log.info("[ExpiryNotificationGuard] Tabla expiry_alert_sent creada.");
            }
            jdbc.execute("ALTER TABLE expiry_alert_sent ADD COLUMN IF NOT EXISTS slot_hour INTEGER NOT NULL DEFAULT 0");
            jdbc.execute("ALTER TABLE expiry_alert_sent DROP CONSTRAINT IF EXISTS uk_expiry_alert_sent");
            jdbc.execute(
                    "DO $$ BEGIN " +
                            "IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_expiry_alert_sent_slot') THEN " +
                            "ALTER TABLE expiry_alert_sent ADD CONSTRAINT uk_expiry_alert_sent_slot " +
                            "UNIQUE (business_id, source_type, source_id, threshold_days, slot_hour); " +
                            "END IF; END $$;"
            );
        } catch (Exception e) {
            log.warn("[ExpiryNotificationGuard] No se pudo asegurar el esquema: {}", e.getMessage());
        }
    }
}
