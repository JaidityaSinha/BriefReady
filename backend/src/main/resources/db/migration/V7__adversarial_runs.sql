CREATE TABLE IF NOT EXISTS adversarial_runs (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    created_by_user_id UUID NOT NULL REFERENCES app_users(id),
    brief_version_id UUID REFERENCES brief_versions(id) ON DELETE SET NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('PENDING', 'RUNNING', 'COMPLETED', 'PARTIALLY_COMPLETED', 'FAILED')),
    context_snapshot TEXT NOT NULL,
    content_hash VARCHAR(64) NOT NULL,
    created_at TIMESTAMP NOT NULL,
    started_at TIMESTAMP,
    completed_at TIMESTAMP,
    failure_message VARCHAR(500)
);
CREATE INDEX IF NOT EXISTS idx_adversarial_runs_project_created
    ON adversarial_runs(project_id, created_at);
CREATE UNIQUE INDEX IF NOT EXISTS ux_adversarial_runs_one_active_per_project
    ON adversarial_runs(project_id) WHERE status IN ('PENDING', 'RUNNING');

CREATE TABLE IF NOT EXISTS adversarial_findings (
    id UUID PRIMARY KEY,
    run_id UUID NOT NULL REFERENCES adversarial_runs(id) ON DELETE CASCADE,
    ai_temp_id VARCHAR(40) NOT NULL,
    analyst VARCHAR(24) NOT NULL CHECK (analyst IN ('EDGE_CASE', 'SECURITY', 'FAILURE', 'FEASIBILITY')),
    title VARCHAR(200) NOT NULL,
    failure_scenario TEXT NOT NULL,
    severity VARCHAR(16) NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH')),
    likelihood VARCHAR(16) NOT NULL CHECK (likelihood IN ('LOW', 'MEDIUM', 'HIGH')),
    confidence DOUBLE PRECISION NOT NULL CHECK (confidence >= 0 AND confidence <= 1),
    priority VARCHAR(16) NOT NULL CHECK (priority IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    risk_basis VARCHAR(24) NOT NULL CHECK (risk_basis IN ('CONFIRMED', 'CONDITIONAL', 'UNSPECIFIED')),
    affected_requirement_ids TEXT NOT NULL,
    evidence TEXT NOT NULL,
    assumptions TEXT NOT NULL,
    open_questions TEXT NOT NULL,
    suggested_mitigation TEXT NOT NULL,
    original_output TEXT NOT NULL,
    review_status VARCHAR(16) NOT NULL CHECK (review_status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'ADDRESSED')),
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uk_adversarial_findings_run_temp_id UNIQUE (run_id, ai_temp_id)
);
CREATE INDEX IF NOT EXISTS idx_adversarial_findings_run ON adversarial_findings(run_id);
