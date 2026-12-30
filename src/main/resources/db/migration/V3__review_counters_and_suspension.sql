-- Per-entry totals (cheap to read and sort by) and the ability to pause an entry.
ALTER TABLE review_state
    ADD COLUMN reviews   INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN failures  INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN suspended BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE review_state s
SET reviews  = c.total,
    failures = c.failed
FROM (SELECT entry_id,
             count(*)                                   AS total,
             count(*) FILTER (WHERE result = 'STRUGGLED') AS failed
      FROM review_log
      GROUP BY entry_id) c
WHERE c.entry_id = s.entry_id;

CREATE INDEX ix_review_state_failures ON review_state (failures) WHERE failures > 0;
