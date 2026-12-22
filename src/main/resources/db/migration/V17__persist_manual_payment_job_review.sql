ALTER TABLE payment_processing_jobs
    DROP CONSTRAINT payment_processing_jobs_status_check;

ALTER TABLE payment_processing_jobs
    ADD CONSTRAINT payment_processing_jobs_status_check
    CHECK (status IN ('QUEUED', 'PROCESSING', 'PROCESSING_UNKNOWN', 'SUCCEEDED', 'FAILED', 'MANUAL_REVIEW'));

CREATE INDEX payment_processing_jobs_manual_review_idx
    ON payment_processing_jobs (updated_at, created_at)
    WHERE status = 'MANUAL_REVIEW';

CREATE TABLE payment_processing_job_reviews (
    id uuid PRIMARY KEY,
    job_id uuid NOT NULL REFERENCES payment_processing_jobs(id),
    payment_id uuid NOT NULL REFERENCES payments(id),
    admin_user_id uuid NOT NULL REFERENCES users(user_id),
    action varchar(48) NOT NULL,
    note text NOT NULL,
    created_at timestamp(6) with time zone NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT payment_processing_job_reviews_action_check CHECK (
        action IN ('RETRY_RECONCILIATION', 'CONFIRM_NO_CHARGE_AND_CLOSE')
    )
);

CREATE INDEX payment_processing_job_reviews_job_idx
    ON payment_processing_job_reviews (job_id, created_at DESC);
