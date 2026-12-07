-- V9__create_notifications_table.sql

CREATE TABLE notifications (
    id         UUID         PRIMARY KEY,
    user_id    UUID         NOT NULL,
    type       VARCHAR(50)  NOT NULL,
    title      VARCHAR(120) NOT NULL,
    message    VARCHAR(500) NOT NULL,
    session_id UUID         NOT NULL,
    dedup_key  VARCHAR(255) NOT NULL,
    read       BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    read_at    TIMESTAMPTZ,

    CONSTRAINT fk_notifications_user
        FOREIGN KEY (user_id)
        REFERENCES users(user_id)
        ON DELETE CASCADE,

    CONSTRAINT fk_notifications_session
        FOREIGN KEY (session_id)
        REFERENCES sessions(session_id)
        ON DELETE CASCADE,

    CONSTRAINT uk_notifications_user_dedup_key
        UNIQUE (user_id, dedup_key),

    CONSTRAINT ck_notifications_type
        CHECK (type IN (
            'SESSION_SCHEDULED',
            'SESSION_RESCHEDULED',
            'SESSION_CANCELLED_BY_SPECIALIST',
            'SESSION_CANCELLED_BY_CLIENT',
            'SESSION_COMPLETION_REQUESTED',
            'SESSION_REVIEW_REQUESTED'
        )),

    CONSTRAINT ck_notifications_read_consistency
        CHECK (
            (read = TRUE AND read_at IS NOT NULL)
            OR
            (read = FALSE AND read_at IS NULL)
        )
);

CREATE INDEX idx_notifications_user_created_id
    ON notifications (user_id, created_at DESC, id DESC);

CREATE INDEX idx_notifications_user_unread_created_id
    ON notifications (user_id, created_at DESC, id DESC)
    WHERE read = FALSE;
