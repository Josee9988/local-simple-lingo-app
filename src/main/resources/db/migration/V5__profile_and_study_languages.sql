-- Who is studying what. The app is not tied to any language pair: the learner picks the language they speak
-- (the "base language": the app speaks it and translations go into it) and any number of languages to study,
-- each with a CEFR level that tunes tips and optional starter packs.

CREATE TABLE profile (
    id            SMALLINT    PRIMARY KEY CHECK (id = 1),   -- a single learner per installation
    base_language VARCHAR(8)  NOT NULL,
    onboarded     BOOLEAN     NOT NULL DEFAULT FALSE
);
INSERT INTO profile (id, base_language, onboarded) VALUES (1, 'es', FALSE);

CREATE TABLE study_language (
    code       VARCHAR(8)  PRIMARY KEY,
    level      VARCHAR(2),                                  -- A1..C2; NULL = not said
    position   INTEGER     NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Installations that already hold entries keep working: every language in use becomes a study language.
INSERT INTO study_language (code, position)
SELECT language, (row_number() OVER (ORDER BY language))::int FROM (SELECT DISTINCT language FROM entry) used;
UPDATE profile SET onboarded = TRUE WHERE EXISTS (SELECT 1 FROM entry);
