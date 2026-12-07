ALTER TABLE sessions
    ADD CONSTRAINT fk_sessions_client_user
        FOREIGN KEY (client_id)
        REFERENCES users(user_id);

ALTER TABLE sessions
    ADD CONSTRAINT fk_sessions_specialist_user
        FOREIGN KEY (specialist_id)
        REFERENCES users(user_id);
