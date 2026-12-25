-- BLAST SPAM — Ephemeral Storage Schema (Optional Self-Hosted Persistence)
-- Notice: Zero user/account/profile tables by design.

CREATE TABLE IF NOT EXISTS rooms (
    id TEXT PRIMARY KEY,
    is_public BOOLEAN NOT NULL DEFAULT FALSE,
    disappear_seconds BIGINT NOT NULL DEFAULT 0,
    created_at BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS messages (
    message_id TEXT PRIMARY KEY,
    room_id TEXT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
    payload_json TEXT NOT NULL,
    edit_secret_hash TEXT,
    created_at BIGINT NOT NULL,
    expires_at BIGINT
);

CREATE INDEX IF NOT EXISTS idx_messages_room_time ON messages(room_id, created_at);
CREATE INDEX IF NOT EXISTS idx_messages_expiry ON messages(expires_at) WHERE expires_at IS NOT NULL;
