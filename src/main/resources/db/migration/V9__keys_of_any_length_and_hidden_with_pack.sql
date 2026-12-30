-- The key that tells duplicates apart can be long (a note in Chinese is thousands of bytes), and PostgreSQL does not index
-- values over about 2,700 bytes: its hash is what has to be unique. The other index is for looking keys up.
ALTER TABLE entry DROP CONSTRAINT uq_entry_dedup;
CREATE UNIQUE INDEX uq_entry_dedup ON entry (language, md5(dedup_key));
CREATE INDEX idx_entry_dedup_key ON entry USING hash (dedup_key);

-- Hiding a pack pauses its entries, and showing it resumes those and only those: the ones paused one by one stay paused.
ALTER TABLE review_state ADD COLUMN hidden_with_pack BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE review_state SET hidden_with_pack = TRUE
WHERE suspended AND entry_id IN (
    SELECT e.id FROM entry e LEFT JOIN installed_pack p ON p.pack_id = e.pack_id
    WHERE e.pack_id IS NOT NULL AND (p.visible = FALSE OR (SELECT NOT starter_material FROM profile WHERE id = 1)));
