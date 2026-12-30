-- Photos of notes: an entry of type IMAGE keeps its picture (and a small thumbnail) here.
CREATE TABLE entry_image (
    entry_id     BIGINT      PRIMARY KEY REFERENCES entry (id) ON DELETE CASCADE,
    content_type VARCHAR(32) NOT NULL,
    data         BYTEA       NOT NULL,
    thumb_type   VARCHAR(32),
    thumbnail    BYTEA,
    size_bytes   INTEGER     NOT NULL,
    sha256       VARCHAR(64) NOT NULL
);

-- The browser saves every answer the moment it is given and retries when offline;
-- a client-generated reference makes a retried answer count only once.
ALTER TABLE review_log ADD COLUMN client_ref UUID;
CREATE UNIQUE INDEX ux_review_log_client_ref ON review_log (client_ref) WHERE client_ref IS NOT NULL;
