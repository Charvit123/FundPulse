-- People who may see or change operations. There is no sign-up: an account is made by the command in docs/OPERATIONS.md.
CREATE TABLE admin_account (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username            TEXT        NOT NULL UNIQUE CHECK (username ~ '^[a-z0-9][a-z0-9._-]{2,39}$'),
    role                TEXT        NOT NULL CHECK (role IN ('VIEWER', 'OPERATOR')),
    password_hash       TEXT        NOT NULL,
    code_secret         TEXT,
    last_code_step      BIGINT,
    failed_sign_ins     INTEGER     NOT NULL DEFAULT 0,
    locked_until        TIMESTAMPTZ,
    credentials_version INTEGER     NOT NULL DEFAULT 1,
    disabled            BOOLEAN     NOT NULL DEFAULT FALSE,
    changed_at          TIMESTAMPTZ NOT NULL
);
COMMENT ON COLUMN admin_account.code_secret IS 'Secret of the one-time codes, encrypted with FUNDPULSE_ADMIN_CODE_KEY';
COMMENT ON COLUMN admin_account.last_code_step IS 'The time step of the last code that was used, so that no code works twice';
COMMENT ON COLUMN admin_account.credentials_version IS 'Goes up with every change of the account, which ends its sessions';

-- Who did what. Rows can only be added.
CREATE TABLE admin_audit_entry (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    at         TIMESTAMPTZ NOT NULL,
    actor      TEXT        NOT NULL,
    action     TEXT        NOT NULL,
    target     TEXT,
    outcome    TEXT        NOT NULL,
    details    JSONB,
    request_id TEXT
);
COMMENT ON COLUMN admin_audit_entry.actor IS 'A username, "token" for the shared token, or "command" for the account command';
COMMENT ON COLUMN admin_audit_entry.request_id IS 'The same in both entries of one action, and in the server log';

CREATE FUNCTION refuse_audit_change() RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'admin_audit_entry can only be added to';
END $$;
CREATE TRIGGER admin_audit_entry_append_only BEFORE UPDATE OR DELETE OR TRUNCATE ON admin_audit_entry
    FOR EACH STATEMENT EXECUTE FUNCTION refuse_audit_change();

-- Operators can now start the estimate job too.
ALTER TABLE estimate_run ADD COLUMN started_by TEXT NOT NULL DEFAULT 'SCHEDULE'
    CHECK (started_by IN ('SCHEDULE', 'OPERATOR'));

-- The lists of rejected data show the newest first.
CREATE INDEX rejected_price_by_time ON rejected_price (last_seen_at DESC);
CREATE INDEX rejected_nav_by_time ON rejected_nav (last_seen_at DESC);
