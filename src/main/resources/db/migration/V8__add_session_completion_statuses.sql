-- V8__add_session_completion_statuses.sql

ALTER TABLE sessions
    DROP CONSTRAINT sessions_status_check;

ALTER TABLE sessions
    ADD CONSTRAINT sessions_status_check
        CHECK (
            status IN (
                'SCHEDULING',
                'AWAITING_PAYMENT',
                'CONFIRMED',
                'PENDING_COMPLETION',
                'CANCELLED',
                'COMPLETED',
                'NO_SHOW'
            )
        );
