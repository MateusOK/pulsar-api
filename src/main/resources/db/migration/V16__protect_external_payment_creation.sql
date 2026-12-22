ALTER TABLE payments
    ADD COLUMN external_creation_may_have_started_at timestamp(6) with time zone;
