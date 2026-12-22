ALTER TABLE payments ALTER COLUMN session_id DROP NOT NULL;
ALTER TABLE payments ADD COLUMN booking_attempt_id uuid REFERENCES booking_attempts(id);

ALTER TABLE payments
    ADD CONSTRAINT payments_booking_or_session_check CHECK (
        (session_id IS NOT NULL AND booking_attempt_id IS NULL)
        OR (session_id IS NULL AND booking_attempt_id IS NOT NULL)
    );

CREATE UNIQUE INDEX payments_booking_attempt_unique ON payments (booking_attempt_id)
    WHERE booking_attempt_id IS NOT NULL;
