-- Manual ordering of the entry list. Sparse numbers so one entry can be moved without renumbering the rest.
ALTER TABLE entry ADD COLUMN position BIGINT;

UPDATE entry e
SET position = r.rn * 1024
FROM (SELECT id, row_number() OVER (ORDER BY created_at DESC, id DESC) AS rn FROM entry) r
WHERE e.id = r.id;

ALTER TABLE entry ALTER COLUMN position SET NOT NULL;
CREATE INDEX ix_entry_position ON entry (position);
