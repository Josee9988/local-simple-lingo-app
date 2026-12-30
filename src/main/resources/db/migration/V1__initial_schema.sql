CREATE TABLE entry (
    id              BIGSERIAL PRIMARY KEY,
    language        VARCHAR(8)  NOT NULL DEFAULT 'it',
    front           TEXT        NOT NULL,
    back            TEXT        NOT NULL,
    type            VARCHAR(8)  NOT NULL,
    type_overridden BOOLEAN     NOT NULL DEFAULT FALSE,
    -- normalised "front|back", used to detect duplicates while importing
    dedup_key       TEXT        NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL,
    updated_at      TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_entry_dedup UNIQUE (language, dedup_key)
);

-- One schedule per entry: its own state, difficulty and calendar.
CREATE TABLE review_state (
    entry_id         BIGINT           PRIMARY KEY REFERENCES entry (id) ON DELETE CASCADE,
    state            VARCHAR(16)      NOT NULL,
    stability        DOUBLE PRECISION,
    difficulty       DOUBLE PRECISION,
    lapses           INTEGER          NOT NULL DEFAULT 0,
    streak           INTEGER          NOT NULL DEFAULT 0,
    last_reviewed_at TIMESTAMPTZ,
    due_at           TIMESTAMPTZ      NOT NULL,
    next_direction   VARCHAR(8)       NOT NULL,
    exercise_level   VARCHAR(8)       NOT NULL
);

CREATE INDEX ix_review_state_due ON review_state (due_at);
CREATE INDEX ix_review_state_state ON review_state (state);

-- Append-only history: statistics today, FSRS parameter optimisation tomorrow.
CREATE TABLE review_log (
    id              BIGSERIAL PRIMARY KEY,
    entry_id        BIGINT      NOT NULL REFERENCES entry (id) ON DELETE CASCADE,
    reviewed_at     TIMESTAMPTZ NOT NULL,
    direction       VARCHAR(8)  NOT NULL,
    exercise_level  VARCHAR(8)  NOT NULL,
    result          VARCHAR(16) NOT NULL,
    typed_answer    TEXT,
    state_before    VARCHAR(16) NOT NULL,
    state_after     VARCHAR(16) NOT NULL,
    stability_after DOUBLE PRECISION NOT NULL
);

CREATE INDEX ix_review_log_entry ON review_log (entry_id);
CREATE INDEX ix_review_log_reviewed_at ON review_log (reviewed_at);
