CREATE TABLE application_message (
    id uuid PRIMARY KEY,
    application_id uuid NOT NULL REFERENCES application(id) ON DELETE CASCADE,
    sender_id uuid NOT NULL REFERENCES app_user(id),
    request_id uuid NOT NULL,
    body text NOT NULL CHECK (char_length(body) BETWEEN 1 AND 2000),
    sent_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (application_id, sender_id, request_id)
);
CREATE INDEX application_message_history_idx ON application_message(application_id, sent_at DESC, id DESC);
