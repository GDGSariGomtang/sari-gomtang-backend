CREATE TABLE social_accounts (
                                 provider VARCHAR(10) NOT NULL,
                                 subject_hash CHAR(64) NOT NULL,
                                 user_id CHAR(36) NOT NULL,

                                 PRIMARY KEY (provider, subject_hash),

                                 CONSTRAINT uq_social_account_user_provider
                                     UNIQUE (user_id, provider),

                                 CONSTRAINT fk_social_account_user
                                     FOREIGN KEY (user_id) REFERENCES users (id),

                                 CONSTRAINT ck_social_account_provider
                                     CHECK (provider IN ('google', 'kakao'))
);
