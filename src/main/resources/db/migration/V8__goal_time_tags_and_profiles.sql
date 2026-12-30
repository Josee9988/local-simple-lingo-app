-- A daily goal (reviews a day) and the memory objective: how likely you want to remember a card when it comes back.
ALTER TABLE profile
    ADD COLUMN daily_goal        INTEGER          NOT NULL DEFAULT 10 CHECK (daily_goal BETWEEN 1 AND 500),
    ADD COLUMN desired_retention DOUBLE PRECISION NOT NULL DEFAULT 0.90 CHECK (desired_retention BETWEEN 0.70 AND 0.97);

-- How long each review took (milliseconds), when the browser could tell: study time, and how long a session will last.
ALTER TABLE review_log ADD COLUMN duration_ms INTEGER;

-- Free labels to organise entries ("viaje, trabajo"): lower case, separated by commas.
ALTER TABLE entry ADD COLUMN tags VARCHAR(500) NOT NULL DEFAULT '';

-- The learner profiles earned so far, and the day each one was first earned.
CREATE TABLE earned_persona (
    id        VARCHAR(40) PRIMARY KEY,
    earned_on DATE NOT NULL
);
