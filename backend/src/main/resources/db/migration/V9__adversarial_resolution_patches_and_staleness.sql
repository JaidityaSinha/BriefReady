ALTER TABLE adversarial_runs ADD COLUMN IF NOT EXISTS stale BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE adversarial_runs ADD COLUMN IF NOT EXISTS stale_reason VARCHAR(500);
ALTER TABLE adversarial_runs ADD COLUMN IF NOT EXISTS stale_at TIMESTAMP;
ALTER TABLE adversarial_findings ADD COLUMN IF NOT EXISTS resolution_brief_version_id UUID
    REFERENCES brief_versions(id) ON DELETE SET NULL;
ALTER TABLE adversarial_findings ADD COLUMN IF NOT EXISTS resolution_actor_user_id UUID
    REFERENCES app_users(id) ON DELETE SET NULL;
ALTER TABLE adversarial_findings ADD COLUMN IF NOT EXISTS resolution_at TIMESTAMP;
