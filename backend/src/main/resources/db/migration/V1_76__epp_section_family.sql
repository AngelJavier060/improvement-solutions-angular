ALTER TABLE epp_sections ADD COLUMN IF NOT EXISTS epp_family_id BIGINT REFERENCES epp_families(id);

UPDATE epp_sections
SET epp_family_id = (
    SELECT f.id FROM epp_families f
    WHERE UPPER(TRIM(f.code)) = 'EPP'
    ORDER BY f.id
    LIMIT 1
)
WHERE epp_family_id IS NULL;

UPDATE epp_sections
SET epp_family_id = (SELECT f.id FROM epp_families f ORDER BY f.id LIMIT 1)
WHERE epp_family_id IS NULL;

DROP INDEX IF EXISTS uk_epp_sections_code;
DROP INDEX IF EXISTS uk_epp_sections_name_ci;

CREATE UNIQUE INDEX IF NOT EXISTS uk_epp_sections_family_code
    ON epp_sections (epp_family_id, code)
    WHERE epp_family_id IS NOT NULL AND code IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_epp_sections_family_name
    ON epp_sections (epp_family_id, LOWER(TRIM(name)))
    WHERE epp_family_id IS NOT NULL;
