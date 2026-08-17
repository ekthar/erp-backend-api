
CREATE TABLE password_reset_tokens (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(255) NOT NULL,
    expiry_date TIMESTAMP WITH TIME ZONE NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- Foreign Key linkage to users table
    CONSTRAINT fk_password_reset_tokens_user
    FOREIGN KEY (user_id)
    REFERENCES users (id)
    ON DELETE CASCADE,

    -- Token hash must be unique
    CONSTRAINT uk_password_reset_tokens_token_hash UNIQUE (token_hash)
);

-- Indexes for performance during token validation and cleanup jobs
CREATE INDEX idx_password_reset_tokens_hash_used
    ON password_reset_tokens (token_hash, used);

CREATE INDEX idx_password_reset_tokens_expiry
    ON password_reset_tokens (expiry_date);