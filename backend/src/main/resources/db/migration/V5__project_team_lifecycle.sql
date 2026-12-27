CREATE TABLE IF NOT EXISTS project_invitations (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    email VARCHAR(320) NOT NULL,
    role VARCHAR(24) NOT NULL CHECK (role IN ('PROJECT_MANAGER', 'DEVELOPER', 'VIEWER')),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'EXPIRED', 'REVOKED')),
    invited_by_user_id UUID NOT NULL REFERENCES app_users(id),
    accepted_by_user_id UUID REFERENCES app_users(id),
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL,
    accepted_at TIMESTAMP,
    revoked_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_project_invitations_project_id ON project_invitations(project_id);
CREATE INDEX IF NOT EXISTS idx_project_invitations_email ON project_invitations(email);
CREATE INDEX IF NOT EXISTS idx_project_invitations_pending_email ON project_invitations(project_id, email) WHERE status = 'PENDING';

CREATE TABLE IF NOT EXISTS ownership_transfers (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    from_user_id UUID NOT NULL REFERENCES app_users(id),
    to_user_id UUID NOT NULL REFERENCES app_users(id),
    token_hash VARCHAR(64) NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'EXPIRED', 'REVOKED')),
    expires_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP NOT NULL,
    accepted_at TIMESTAMP,
    revoked_at TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_ownership_transfers_project_id ON ownership_transfers(project_id);
CREATE INDEX IF NOT EXISTS idx_ownership_transfers_pending_project ON ownership_transfers(project_id) WHERE status = 'PENDING';

CREATE TABLE IF NOT EXISTS project_audit_events (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    actor_user_id UUID REFERENCES app_users(id) ON DELETE SET NULL,
    subject_user_id UUID REFERENCES app_users(id) ON DELETE SET NULL,
    event_type VARCHAR(48) NOT NULL,
    previous_role VARCHAR(24),
    next_role VARCHAR(24),
    details VARCHAR(500),
    created_at TIMESTAMP NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_project_audit_events_project_created ON project_audit_events(project_id, created_at);
