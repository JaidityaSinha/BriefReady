ALTER TABLE scope_changes
    ADD COLUMN IF NOT EXISTS ai_suggested_type VARCHAR(30),
    ADD COLUMN IF NOT EXISTS ai_confidence DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS ai_affected_requirement_ids TEXT,
    ADD COLUMN IF NOT EXISTS classification_resolved_by_user_id UUID REFERENCES app_users(id),
    ADD COLUMN IF NOT EXISTS classification_resolved_at TIMESTAMP;

UPDATE scope_changes
SET ai_suggested_type = change_type
WHERE ai_suggested_type IS NULL;

UPDATE scope_changes
SET ai_affected_requirement_ids = affected_requirement_ids
WHERE ai_affected_requirement_ids IS NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'ck_scope_changes_ai_confidence'
    ) THEN
        ALTER TABLE scope_changes
            ADD CONSTRAINT ck_scope_changes_ai_confidence
            CHECK (ai_confidence IS NULL OR (ai_confidence >= 0 AND ai_confidence <= 1));
    END IF;
END $$;
