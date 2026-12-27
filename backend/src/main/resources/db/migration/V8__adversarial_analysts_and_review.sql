CREATE TABLE IF NOT EXISTS adversarial_analyst_executions (
    id UUID PRIMARY KEY, run_id UUID NOT NULL REFERENCES adversarial_runs(id) ON DELETE CASCADE,
    analyst VARCHAR(24) NOT NULL CHECK (analyst IN ('EDGE_CASE','SECURITY','FAILURE','FEASIBILITY')),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING','RUNNING','COMPLETED','FAILED')),
    attempts INTEGER NOT NULL DEFAULT 0, retry_history TEXT NOT NULL DEFAULT '[]',
    failure_message VARCHAR(500), started_at TIMESTAMP, completed_at TIMESTAMP,
    CONSTRAINT uk_adversarial_analyst_run UNIQUE(run_id, analyst)
);
ALTER TABLE adversarial_findings ADD COLUMN IF NOT EXISTS analysts TEXT NOT NULL DEFAULT '[]';
ALTER TABLE adversarial_findings ADD COLUMN IF NOT EXISTS resolution TEXT;
ALTER TABLE adversarial_findings ADD COLUMN IF NOT EXISTS merged_into_finding_id UUID
    REFERENCES adversarial_findings(id) ON DELETE SET NULL;
CREATE TABLE IF NOT EXISTS adversarial_finding_relationships (
    id UUID PRIMARY KEY,
    source_finding_id UUID NOT NULL REFERENCES adversarial_findings(id) ON DELETE CASCADE,
    target_finding_id UUID NOT NULL REFERENCES adversarial_findings(id) ON DELETE CASCADE,
    relationship_type VARCHAR(16) NOT NULL CHECK (relationship_type IN ('DUPLICATE','RELATED','INDEPENDENT')),
    reason VARCHAR(500),
    CONSTRAINT uk_adversarial_finding_relationship UNIQUE(source_finding_id, target_finding_id),
    CONSTRAINT ck_adversarial_finding_relationship_direction CHECK(source_finding_id <> target_finding_id)
);
CREATE TABLE IF NOT EXISTS adversarial_finding_review_events (
    id UUID PRIMARY KEY,
    finding_id UUID NOT NULL REFERENCES adversarial_findings(id) ON DELETE CASCADE,
    actor_user_id UUID NOT NULL REFERENCES app_users(id), status VARCHAR(16) NOT NULL,
    resolution TEXT, created_at TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_finding_review_event_finding
    ON adversarial_finding_review_events(finding_id, created_at);
