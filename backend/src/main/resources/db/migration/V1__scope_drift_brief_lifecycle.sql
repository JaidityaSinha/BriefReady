ALTER TABLE requirements
    ADD COLUMN IF NOT EXISTS approved_title VARCHAR(200),
    ADD COLUMN IF NOT EXISTS approved_description TEXT,
    ADD COLUMN IF NOT EXISTS active BOOLEAN;

ALTER TABLE requirements
    ALTER COLUMN active SET DEFAULT TRUE;

UPDATE requirements
SET active = TRUE
WHERE active IS NULL;

ALTER TABLE requirements
    ALTER COLUMN active SET NOT NULL;

UPDATE requirements
SET approved_title = title,
    approved_description = description
WHERE approval_status = 'APPROVED'
  AND approved_title IS NULL;

UPDATE requirements AS target
SET approved_title = (
        SELECT requirement_snapshot ->> 'title'
        FROM brief_versions AS version
        CROSS JOIN LATERAL jsonb_array_elements(
            COALESCE(version.snapshot::jsonb -> 'requirements', '[]'::jsonb)
        ) AS items(requirement_snapshot)
        WHERE version.project_id = target.project_id
          AND items.requirement_snapshot ->> 'id' = target.id::text
          AND items.requirement_snapshot ->> 'approvalStatus' = 'APPROVED'
        ORDER BY version.version_number DESC
        LIMIT 1
    ),
    approved_description = (
        SELECT items.requirement_snapshot ->> 'description'
        FROM brief_versions AS version
        CROSS JOIN LATERAL jsonb_array_elements(
            COALESCE(version.snapshot::jsonb -> 'requirements', '[]'::jsonb)
        ) AS items(requirement_snapshot)
        WHERE version.project_id = target.project_id
          AND items.requirement_snapshot ->> 'id' = target.id::text
          AND items.requirement_snapshot ->> 'approvalStatus' = 'APPROVED'
        ORDER BY version.version_number DESC
        LIMIT 1
    )
WHERE target.approved_title IS NULL
  AND EXISTS (
      SELECT 1
      FROM brief_versions AS version
      CROSS JOIN LATERAL jsonb_array_elements(
          COALESCE(version.snapshot::jsonb -> 'requirements', '[]'::jsonb)
      ) AS items(requirement_snapshot)
      WHERE version.project_id = target.project_id
        AND items.requirement_snapshot ->> 'id' = target.id::text
        AND items.requirement_snapshot ->> 'approvalStatus' = 'APPROVED'
  );

ALTER TABLE scope_changes
    ADD COLUMN IF NOT EXISTS resulting_requirement_id UUID,
    ADD COLUMN IF NOT EXISTS removal_review_status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS requirement_review_status VARCHAR(20),
    ADD COLUMN IF NOT EXISTS removal_reviewed_at TIMESTAMP;

ALTER TABLE evidence
    ADD COLUMN IF NOT EXISTS scope_change_id UUID,
    ADD COLUMN IF NOT EXISTS lifecycle_status VARCHAR(40);

ALTER TABLE evidence
    ALTER COLUMN lifecycle_status SET DEFAULT 'ACTIVE';

UPDATE evidence
SET lifecycle_status = 'ACTIVE'
WHERE lifecycle_status IS NULL;

ALTER TABLE evidence
    ALTER COLUMN lifecycle_status SET NOT NULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_scope_changes_resulting_requirement'
    ) THEN
        ALTER TABLE scope_changes
            ADD CONSTRAINT fk_scope_changes_resulting_requirement
            FOREIGN KEY (resulting_requirement_id)
            REFERENCES requirements(id);
    END IF;
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'fk_evidence_scope_change'
    ) THEN
        ALTER TABLE evidence
            ADD CONSTRAINT fk_evidence_scope_change
            FOREIGN KEY (scope_change_id)
            REFERENCES scope_changes(id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_evidence_scope_change_id
    ON evidence(scope_change_id);

DO $$
BEGIN
    IF EXISTS (
        SELECT project_id, version_number
        FROM brief_versions
        GROUP BY project_id, version_number
        HAVING COUNT(*) > 1
    ) THEN
        RAISE EXCEPTION
            'Cannot enforce unique brief version order: duplicate project/version rows exist';
    END IF;
END $$;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint
        WHERE conname = 'uk_brief_versions_project_version'
          AND conrelid = 'brief_versions'::regclass
    ) THEN
        ALTER TABLE brief_versions
            ADD CONSTRAINT uk_brief_versions_project_version
            UNIQUE (project_id, version_number);
    END IF;
END $$;
