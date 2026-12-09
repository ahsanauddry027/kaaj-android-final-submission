CREATE TABLE skill_certificate (
    id uuid PRIMARY KEY DEFAULT uuidv7(),
    seeker_id uuid NOT NULL REFERENCES app_user(id),
    submission_id uuid NOT NULL,
    skill_id uuid NOT NULL REFERENCES skill(id),
    file_key text UNIQUE,
    status text NOT NULL DEFAULT 'PENDING',
    reason text,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    reviewed_at timestamptz,
    reviewer_id uuid REFERENCES app_user(id),
    UNIQUE (seeker_id, submission_id),
    CHECK ((status = 'PENDING' AND file_key IS NOT NULL AND reviewed_at IS NULL AND reviewer_id IS NULL)
        OR (status IN ('APPROVED', 'REJECTED') AND file_key IS NULL AND reviewed_at IS NOT NULL AND reviewer_id IS NOT NULL)),
    CHECK ((status = 'REJECTED' AND reason IS NOT NULL AND length(trim(reason)) BETWEEN 1 AND 500)
        OR (status <> 'REJECTED' AND reason IS NULL))
);
CREATE INDEX skill_certificate_seeker_idx ON skill_certificate (seeker_id, submitted_at DESC);
CREATE INDEX skill_certificate_queue_idx ON skill_certificate (submitted_at) WHERE status = 'PENDING';
