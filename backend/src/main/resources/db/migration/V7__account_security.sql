ALTER TABLE accounts ADD COLUMN email_verified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE accounts ADD COLUMN credential_version BIGINT NOT NULL DEFAULT 0;
UPDATE accounts SET email_verified=TRUE WHERE role='ADMIN';
CREATE TABLE account_action_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES accounts(id),
    purpose VARCHAR(20) NOT NULL CHECK (purpose IN ('VERIFY','RESET')),
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX account_tokens_account_purpose ON account_action_tokens(account_id,purpose);
CREATE TABLE auth_throttle (
    key_hash VARCHAR(64) NOT NULL,
    bucket_start BIGINT NOT NULL,
    attempts INTEGER NOT NULL CHECK (attempts > 0),
    PRIMARY KEY(key_hash,bucket_start)
);
CREATE TABLE audit_events (
    id UUID PRIMARY KEY,
    account_id UUID REFERENCES accounts(id),
    action VARCHAR(80) NOT NULL,
    route VARCHAR(240),
    status INTEGER NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX audit_events_created ON audit_events(created_at DESC);
