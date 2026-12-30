-- Starter material is installed by default for the language and level the learner says they have, and can be hidden.
-- Each entry remembers the pack it came from (NULL = written or imported by the learner), so the learner's own notes
-- always come first and the starter material can be paused as a whole without touching anything else.
ALTER TABLE entry ADD COLUMN pack_id VARCHAR(64);
CREATE INDEX ix_entry_pack ON entry (pack_id) WHERE pack_id IS NOT NULL;

ALTER TABLE profile ADD COLUMN starter_material BOOLEAN NOT NULL DEFAULT TRUE;

-- Packs already installed once are never installed again on their own, so entries the learner deletes stay deleted.
CREATE TABLE installed_pack (
    pack_id      VARCHAR(64) PRIMARY KEY,
    installed_at TIMESTAMPTZ NOT NULL
);
