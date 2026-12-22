CREATE TABLE payment_compensation_jobs (
    id uuid PRIMARY KEY,
    payment_id uuid NOT NULL REFERENCES payments(id),
    status varchar(24) NOT NULL,
    attempts integer NOT NULL DEFAULT 0,
    available_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_until timestamp(6) with time zone,
    lease_token uuid,
    last_error text,
    created_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT payment_compensation_jobs_status_check CHECK (status IN ('QUEUED', 'PROCESSING', 'PROCESSING_UNKNOWN', 'SUCCEEDED')),
    CONSTRAINT payment_compensation_payment_unique UNIQUE (payment_id)
);
CREATE INDEX payment_compensation_claim_idx ON payment_compensation_jobs (available_at, created_at)
    WHERE status IN ('QUEUED', 'PROCESSING_UNKNOWN');
