-- Migration V8: Separate User MFA and Recovery Codes from UserCredential

-- 1. Create table for User MFA configurations
CREATE TABLE IF NOT EXISTS auth.user_mfa (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    mfa_type VARCHAR(32) NOT NULL DEFAULT 'TOTP',
    secret VARCHAR(255) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT FALSE,
    confirmed_at TIMESTAMP,
    last_used_at TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW(),
    created_by UUID,
    updated_by UUID,
    CONSTRAINT uq_user_mfa_type UNIQUE (user_id, mfa_type)
);

CREATE INDEX IF NOT EXISTS idx_user_mfa_user_id ON auth.user_mfa(user_id);

-- 2. Create table for Single-Use Emergency Recovery Codes
CREATE TABLE IF NOT EXISTS auth.user_mfa_recovery_codes (
    id UUID PRIMARY KEY,
    user_mfa_id UUID NOT NULL REFERENCES auth.user_mfa(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    code_hash VARCHAR(255) NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    used_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_user_mfa_recovery_codes_user ON auth.user_mfa_recovery_codes(user_id, used);

-- 3. Data Migration: Copy existing MFA secrets from user_credentials to user_mfa
INSERT INTO auth.user_mfa (id, user_id, mfa_type, secret, enabled, created_at, updated_at)
SELECT gen_random_uuid(), user_id, 'TOTP', mfa_secret, COALESCE(mfa_enabled, false), created_at, updated_at
FROM auth.user_credentials
WHERE mfa_secret IS NOT NULL
ON CONFLICT (user_id, mfa_type) DO NOTHING;

-- 4. Drop MFA columns from user_credentials
ALTER TABLE auth.user_credentials DROP COLUMN IF EXISTS mfa_secret;
ALTER TABLE auth.user_credentials DROP COLUMN IF EXISTS mfa_enabled;
