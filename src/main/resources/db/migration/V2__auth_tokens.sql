CREATE TABLE app_access_tokens (
                                   token_hash CHAR(64) PRIMARY KEY,
                                   user_id CHAR(36) NOT NULL,
                                   expires_at BIGINT NOT NULL,
                                   CONSTRAINT fk_app_access_token_user
                                       FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX ix_app_access_token_expiry
    ON app_access_tokens (user_id, expires_at);

CREATE TABLE auth_sessions (
                               id CHAR(36) PRIMARY KEY,
                               user_id CHAR(36) NOT NULL,
                               expires_at BIGINT NOT NULL,
                               CONSTRAINT uq_auth_session_owner UNIQUE (id, user_id),
                               CONSTRAINT fk_auth_session_user FOREIGN KEY (user_id) REFERENCES users (id)
);

CREATE INDEX ix_auth_session_expiry ON auth_sessions (user_id, expires_at);

CREATE TABLE auth_refresh_tokens (
                                     token_hash CHAR(64) PRIMARY KEY,
                                     session_id CHAR(36) NOT NULL,
                                     used_at BIGINT,
                                     active_slot SMALLINT,
                                     CONSTRAINT uq_auth_refresh_active UNIQUE (session_id, active_slot),
                                     CONSTRAINT fk_auth_refresh_session FOREIGN KEY (session_id) REFERENCES auth_sessions (id) ON DELETE CASCADE,
                                     CONSTRAINT ck_auth_refresh_state CHECK (
                                         (used_at IS NULL AND active_slot IS NOT NULL AND active_slot = 1)
                                             OR (used_at IS NOT NULL AND active_slot IS NULL)
                                         )
);

ALTER TABLE app_access_tokens ADD COLUMN session_id CHAR(36);

ALTER TABLE app_access_tokens ADD CONSTRAINT fk_app_access_token_session
    FOREIGN KEY (session_id, user_id) REFERENCES auth_sessions (id, user_id) ON DELETE CASCADE;
