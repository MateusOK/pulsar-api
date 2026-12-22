-- Legacy sessions have no created_at, so an exact remaining checkout TTL cannot be
-- reconstructed. Keep future unpaid checkouts reserved for one final 15-minute window.
-- Paid legacy sessions become confirmed; terminal/unpayable rows are cancelled.

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM sessions s
        JOIN payments p ON p.session_id = s.session_id
        WHERE s.status = 'AWAITING_PAYMENT'
        GROUP BY s.session_id
        HAVING count(*) > 1
    ) THEN
        RAISE EXCEPTION 'Cannot migrate legacy awaiting-payment sessions with multiple payments; reconcile them before migration';
    END IF;
END $$;

INSERT INTO booking_attempts (
    id, client_id, specialist_id, start_at, end_at, status, expires_at,
    idempotency_key, request_hash, created_at, updated_at
)
SELECT gen_random_uuid(), s.client_id, s.specialist_id, s.start_at, s.end_at,
       CASE WHEN s.start_at > (CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo')
            THEN 'PENDING_PAYMENT' ELSE 'CANCELLED' END,
       CASE WHEN s.start_at > (CURRENT_TIMESTAMP AT TIME ZONE 'America/Sao_Paulo')
            THEN statement_timestamp() + interval '15 minutes' ELSE statement_timestamp() END,
       'legacy-session:' || s.session_id::text,
       md5('legacy-session:' || s.session_id::text),
       statement_timestamp(), statement_timestamp()
FROM sessions s
JOIN payments p ON p.session_id = s.session_id
WHERE s.status = 'AWAITING_PAYMENT'
  AND p.payment_status IN ('CREATED', 'PENDING', 'OVERDUE');

UPDATE sessions s
SET status = 'CONFIRMED'
WHERE s.status = 'AWAITING_PAYMENT'
  AND EXISTS (
      SELECT 1 FROM payments p
      WHERE p.session_id = s.session_id AND p.payment_status = 'PAID'
  );

UPDATE sessions s
SET status = 'CANCELLED'
WHERE s.status = 'AWAITING_PAYMENT'
  AND NOT EXISTS (
      SELECT 1 FROM payments p
      WHERE p.session_id = s.session_id AND p.payment_status = 'PAID'
  );

UPDATE payments p
SET session_id = NULL,
    booking_attempt_id = a.id,
    payment_status = CASE
        WHEN a.status = 'CANCELLED' AND p.payment_status IN ('CREATED', 'PENDING', 'OVERDUE') THEN 'CANCELLED'
        WHEN p.payment_status = 'PENDING' AND p.external_payment_id IS NULL THEN 'CREATED'
        ELSE p.payment_status
    END
FROM booking_attempts a
WHERE p.session_id IS NOT NULL
  AND a.client_id = p.client_id
  AND a.idempotency_key = 'legacy-session:' || p.session_id::text
  AND p.payment_status IN ('CREATED', 'PENDING', 'OVERDUE');

INSERT INTO schedule_occupancies (
    id, specialist_id, start_at, end_at, status, booking_attempt_id, created_at, updated_at
)
SELECT gen_random_uuid(), a.specialist_id, a.start_at, a.end_at,
       CASE WHEN a.status = 'PENDING_PAYMENT' THEN 'RESERVED' ELSE 'CANCELLED' END,
       a.id,
       statement_timestamp(), statement_timestamp()
FROM booking_attempts a
WHERE a.idempotency_key LIKE 'legacy-session:%'
  AND a.status IN ('PENDING_PAYMENT', 'CANCELLED');

INSERT INTO schedule_occupancies (
    id, specialist_id, start_at, end_at, status, session_id, created_at, updated_at
)
SELECT gen_random_uuid(), s.specialist_id, s.start_at, s.end_at, 'CONFIRMED', s.session_id,
       statement_timestamp(), statement_timestamp()
FROM sessions s
WHERE s.status = 'CONFIRMED'
  AND NOT EXISTS (
      SELECT 1 FROM schedule_occupancies o WHERE o.session_id = s.session_id
  );

INSERT INTO payment_processing_jobs (id, payment_id, status, attempts, available_at, created_at, updated_at)
SELECT gen_random_uuid(), p.id, 'QUEUED', 0, statement_timestamp(), statement_timestamp(), statement_timestamp()
FROM payments p
JOIN booking_attempts a ON a.id = p.booking_attempt_id
WHERE p.payment_status = 'CREATED'
  AND p.external_payment_id IS NULL
  AND a.status = 'PENDING_PAYMENT'
  AND NOT EXISTS (
      SELECT 1 FROM payment_processing_jobs j WHERE j.payment_id = p.id
  );

INSERT INTO payment_compensation_jobs (id, payment_id, status, attempts, available_at, created_at, updated_at)
SELECT gen_random_uuid(), p.id, 'QUEUED', 0, statement_timestamp(), statement_timestamp(), statement_timestamp()
FROM payments p
JOIN booking_attempts a ON a.id = p.booking_attempt_id
WHERE a.status = 'CANCELLED'
  AND (p.external_payment_id IS NOT NULL OR p.external_creation_may_have_started_at IS NOT NULL)
  AND NOT EXISTS (
      SELECT 1 FROM payment_compensation_jobs j WHERE j.payment_id = p.id
  );
