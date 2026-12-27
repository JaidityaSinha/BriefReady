CREATE TABLE IF NOT EXISTS project_memberships (
    id UUID PRIMARY KEY,
    project_id UUID NOT NULL REFERENCES projects(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES app_users(id),
    role VARCHAR(24) NOT NULL,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    joined_at TIMESTAMP NOT NULL,
    removed_at TIMESTAMP,
    CONSTRAINT ck_project_memberships_role
        CHECK (role IN ('OWNER', 'PROJECT_MANAGER', 'DEVELOPER', 'VIEWER')),
    CONSTRAINT uk_project_memberships_project_user
        UNIQUE (project_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_project_memberships_user_id
    ON project_memberships(user_id);

CREATE INDEX IF NOT EXISTS idx_project_memberships_project_id
    ON project_memberships(project_id);

CREATE UNIQUE INDEX IF NOT EXISTS ux_project_memberships_active_owner
    ON project_memberships(project_id)
    WHERE active = TRUE AND role = 'OWNER';
