ALTER TABLE booking_attempts ADD COLUMN session_id uuid REFERENCES sessions(session_id);
ALTER TABLE booking_attempts ADD CONSTRAINT booking_attempts_consumed_session_check
    CHECK ((status = 'CONSUMED' AND session_id IS NOT NULL) OR (status <> 'CONSUMED' AND session_id IS NULL));
