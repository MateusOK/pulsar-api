CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE booking_attempts (
    id uuid PRIMARY KEY,
    client_id uuid NOT NULL REFERENCES users(user_id),
    specialist_id uuid NOT NULL REFERENCES users(user_id),
    start_at timestamp(6) without time zone NOT NULL,
    end_at timestamp(6) without time zone NOT NULL,
    status varchar(32) NOT NULL,
    expires_at timestamp(6) with time zone NOT NULL,
    idempotency_key varchar(255) NOT NULL,
    request_hash varchar(64) NOT NULL,
    created_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT booking_attempts_interval_check CHECK (end_at > start_at),
    CONSTRAINT booking_attempts_status_check CHECK (status IN ('PENDING_PAYMENT', 'CONSUMED', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT booking_attempts_idempotency_key UNIQUE (client_id, idempotency_key)
);

CREATE TABLE schedule_occupancies (
    id uuid PRIMARY KEY,
    specialist_id uuid NOT NULL REFERENCES users(user_id),
    start_at timestamp(6) without time zone NOT NULL,
    end_at timestamp(6) without time zone NOT NULL,
    status varchar(16) NOT NULL,
    booking_attempt_id uuid REFERENCES booking_attempts(id),
    session_id uuid REFERENCES sessions(session_id),
    created_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT schedule_occupancies_interval_check CHECK (end_at > start_at),
    CONSTRAINT schedule_occupancies_reference_check CHECK (
        (status = 'RESERVED' AND booking_attempt_id IS NOT NULL AND session_id IS NULL)
        OR (status = 'CONFIRMED' AND booking_attempt_id IS NULL AND session_id IS NOT NULL)
        OR (status IN ('EXPIRED', 'CANCELLED'))
    ),
    CONSTRAINT schedule_occupancies_status_check CHECK (status IN ('RESERVED', 'CONFIRMED', 'EXPIRED', 'CANCELLED')),
    CONSTRAINT schedule_occupancies_attempt_unique UNIQUE (booking_attempt_id),
    CONSTRAINT schedule_occupancies_session_unique UNIQUE (session_id)
);

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM sessions a
        JOIN sessions b
          ON a.specialist_id = b.specialist_id
         AND a.session_id < b.session_id
         AND a.start_at < b.end_at
         AND a.end_at > b.start_at
        WHERE a.status = 'CONFIRMED' AND b.status = 'CONFIRMED'
    ) THEN
        RAISE EXCEPTION 'Cannot install schedule occupancy constraint: confirmed sessions already overlap';
    END IF;
END $$;

INSERT INTO schedule_occupancies (id, specialist_id, start_at, end_at, status, session_id)
SELECT gen_random_uuid(), specialist_id, start_at, end_at, 'CONFIRMED', session_id
FROM sessions
WHERE status = 'CONFIRMED';

ALTER TABLE schedule_occupancies
    ADD CONSTRAINT schedule_occupancies_no_overlap
    EXCLUDE USING gist (
        specialist_id WITH =,
        tsrange(start_at, end_at, '[)') WITH &&
    ) WHERE (status IN ('RESERVED', 'CONFIRMED'));

CREATE TABLE payment_processing_jobs (
    id uuid PRIMARY KEY,
    payment_id uuid NOT NULL REFERENCES payments(id),
    status varchar(32) NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    available_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_until timestamp(6) with time zone,
    lease_token uuid,
    last_error text,
    created_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT payment_processing_jobs_status_check CHECK (status IN ('QUEUED', 'PROCESSING', 'PROCESSING_UNKNOWN', 'SUCCEEDED', 'FAILED')),
    CONSTRAINT payment_processing_jobs_payment_unique UNIQUE (payment_id)
);

CREATE INDEX payment_processing_jobs_claim_idx
    ON payment_processing_jobs (available_at, created_at)
    WHERE status IN ('QUEUED', 'PROCESSING_UNKNOWN');
