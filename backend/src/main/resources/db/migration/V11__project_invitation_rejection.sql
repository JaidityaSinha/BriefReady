ALTER TABLE project_invitations
    DROP CONSTRAINT IF EXISTS project_invitations_status_check;

ALTER TABLE project_invitations
    DROP CONSTRAINT IF EXISTS ck_project_invitations_status;

ALTER TABLE project_invitations
    ADD CONSTRAINT ck_project_invitations_status
        CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'EXPIRED', 'REVOKED'));