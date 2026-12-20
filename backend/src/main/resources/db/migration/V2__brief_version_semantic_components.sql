-- Backfill semantic components without changing historical JSON snapshots.
ALTER TABLE brief_versions
    ADD COLUMN IF NOT EXISTS major_version INTEGER,
    ADD COLUMN IF NOT EXISTS minor_version INTEGER;

UPDATE brief_versions
SET major_version = 1,
    minor_version = version_number - 1
WHERE major_version IS NULL
   OR minor_version IS NULL;

ALTER TABLE brief_versions
    ALTER COLUMN major_version SET NOT NULL,
    ALTER COLUMN minor_version SET NOT NULL;
