-- V33__signup_invitations.sql
-- An instance can be closed to strangers (MURA_REGISTRATION=invitation):
-- an account is then only created from a link an administrator mailed.
-- The invitation is kept once used, so the administrators can see who
-- let whom in.

CREATE TABLE signup_invitations (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    -- Lowercased, like users.email: the account has to use this address.
    email       VARCHAR(255) NOT NULL,
    -- Hashed, like a password reset link: the mail holds the only copy.
    token_hash  VARCHAR(255) NOT NULL,
    -- Who sent it. Kept as null if that administrator's account goes.
    invited_by  UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at  TIMESTAMP   NOT NULL DEFAULT now(),
    expires_at  TIMESTAMP   NOT NULL,
    used_at     TIMESTAMP,
    -- The account it created, null until used or once that account goes.
    user_id     UUID REFERENCES users(id) ON DELETE SET NULL
);

CREATE INDEX idx_signup_invitations_email ON signup_invitations(email);
