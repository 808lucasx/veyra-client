CREATE TABLE sessions (
    token_hash BLOB PRIMARY KEY,
    uuid       TEXT    NOT NULL,
    name       TEXT    NOT NULL,
    expires_at INTEGER NOT NULL
) WITHOUT ROWID;
CREATE INDEX sessions_expiry ON sessions (expires_at);

-- One equipped cosmetic per (player, slot). Cosmetic ids are validated against the catalog.
CREATE TABLE equipped (
    uuid        TEXT    NOT NULL,
    slot        TEXT    NOT NULL,
    cosmetic_id TEXT    NOT NULL,
    updated_at  INTEGER NOT NULL,
    PRIMARY KEY (uuid, slot)
) WITHOUT ROWID;
