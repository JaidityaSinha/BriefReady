ALTER TABLE adversarial_finding_review_events
    ADD COLUMN IF NOT EXISTS brief_version_id UUID REFERENCES brief_versions(id) ON DELETE SET NULL;

ALTER TABLE adversarial_finding_review_events
    ADD COLUMN IF NOT EXISTS event_type VARCHAR(16);

UPDATE adversarial_finding_review_events
SET event_type = 'DECISION'
WHERE event_type IS NULL;

ALTER TABLE adversarial_finding_review_events
    ALTER COLUMN event_type SET DEFAULT 'DECISION',
    ALTER COLUMN event_type SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_finding_review_event_brief_version
    ON adversarial_finding_review_events(brief_version_id);

UPDATE adversarial_finding_review_events review_event
SET brief_version_id = finding.resolution_brief_version_id
FROM adversarial_findings finding
WHERE review_event.finding_id = finding.id
  AND review_event.status = 'ADDRESSED'
  AND finding.resolution_brief_version_id IS NOT NULL
  AND finding.resolution_at = review_event.created_at;