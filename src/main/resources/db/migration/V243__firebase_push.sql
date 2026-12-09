CREATE TABLE push_device (
    id uuid PRIMARY KEY,
    seeker_id uuid NOT NULL REFERENCES app_user(id) ON DELETE CASCADE,
    token text NOT NULL UNIQUE
);

CREATE TABLE push_delivery (
    device_id uuid NOT NULL REFERENCES push_device(id) ON DELETE CASCADE,
    event_id uuid NOT NULL REFERENCES application_event(id) ON DELETE CASCADE,
    next_attempt timestamptz NOT NULL DEFAULT now(),
    attempts integer NOT NULL DEFAULT 0,
    PRIMARY KEY (device_id, event_id)
);
CREATE INDEX push_device_seeker_idx ON push_device(seeker_id);
CREATE INDEX push_delivery_due_idx ON push_delivery(next_attempt);
