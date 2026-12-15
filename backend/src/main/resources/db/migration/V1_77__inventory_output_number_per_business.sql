-- El número de salida es de cada empresa. SAL-2026-0001 puede existir en varias compañías.
-- En producción Flyway está apagado; InventoryOutputTypeSchemaGuard aplica lo mismo al arrancar.

DO $$
DECLARE r record;
BEGIN
    FOR r IN
        SELECT c.conname
        FROM pg_constraint c
        JOIN pg_class t ON c.conrelid = t.oid
        WHERE t.relname = 'inventory_outputs'
          AND c.contype = 'u'
          AND pg_get_constraintdef(c.oid) ILIKE '%output_number%'
          AND pg_get_constraintdef(c.oid) NOT ILIKE '%business_id%'
    LOOP
        EXECUTE format('ALTER TABLE inventory_outputs DROP CONSTRAINT IF EXISTS %I', r.conname);
    END LOOP;

    FOR r IN
        SELECT i.relname AS idx
        FROM pg_index ix
        JOIN pg_class t ON t.oid = ix.indrelid
        JOIN pg_class i ON i.oid = ix.indexrelid
        JOIN pg_attribute a ON a.attrelid = t.oid AND a.attnum = ix.indkey[0]
        WHERE t.relname = 'inventory_outputs'
          AND ix.indisunique
          AND ix.indnkeyatts = 1
          AND NOT ix.indisprimary
          AND a.attname = 'output_number'
    LOOP
        EXECUTE format('DROP INDEX IF EXISTS %I', r.idx);
    END LOOP;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_inventory_outputs_business_number
    ON inventory_outputs (business_id, output_number);
