CREATE TABLE password_accounts (
    user_id CHAR(36) PRIMARY KEY,
    email VARCHAR(254) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    locked_until BIGINT,
    CONSTRAINT uq_password_account_email UNIQUE (email),
    CONSTRAINT fk_password_account_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_password_attempts CHECK (failed_attempts >= 0)
);
