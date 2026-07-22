-- Optional trigram support for catalogue competition title/description search (parameterised only).
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_competition_localisation_title_trgm
    ON minduel.competition_localisation USING GIN (title gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_competition_localisation_description_trgm
    ON minduel.competition_localisation USING GIN (description gin_trgm_ops);
