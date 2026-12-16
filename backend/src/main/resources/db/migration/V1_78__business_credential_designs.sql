CREATE TABLE IF NOT EXISTS business_credential_designs (
    id BIGSERIAL PRIMARY KEY,
    business_id BIGINT NOT NULL REFERENCES businesses(id),
    slot INTEGER NOT NULL,
    file_path VARCHAR(500),
    active BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMP,
    CONSTRAINT uk_business_credential_design_slot UNIQUE (business_id, slot)
);

CREATE INDEX IF NOT EXISTS idx_business_credential_design_biz
    ON business_credential_designs (business_id);
