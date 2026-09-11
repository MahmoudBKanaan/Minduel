-- =============================================================================
-- Minduel performance data: 1,000,000 synthetic accounts (ticket 2237)
-- KB §30.1 launch envelope — registered accounts cardinality for index/history
-- =============================================================================
--
-- PURPOSE
--   Populate a dedicated performance schema with 1e6 synthetic accounts and
--   representative:
--     - session rows (0–3 per account)
--     - profile cardinality (EN/AR, alias uniqueness)
--     - assessment / vector version markers (32-dim affinity)
--     - history distributions (0 / few / many completed battles)
--
-- SAFETY
--   * Synthetic only — emails/aliases under .minduel.perf.invalid
--   * Does NOT write production personal data
--   * Targets schema minduel_perf (not live participant PII paths)
--   * Refuse run unless session GUC minduel.perf_allow_bulk_seed = 'true'
--   * Optional scale-down: SET minduel.perf_account_target = '10000';
--
-- PREREQUISITES
--   PostgreSQL 14+ (generate_series, gen_random_uuid or pgcrypto)
--   Extensions: pgcrypto (or use uuid v5 from md5)
--
-- USAGE (staging/perf DB only)
--   psql "$PERF_DATABASE_URL" \
--     -v ON_ERROR_STOP=1 \
--     -c "SELECT set_config('minduel.perf_allow_bulk_seed','true',false);" \
--     -f tests/performance/data/generate_accounts.sql
--
-- EVIDENCE
--   Record row counts, index sizes, and vacuum stats under
--   build/evidence/performance/data/generate_accounts/
-- =============================================================================

\echo 'Minduel generate_accounts.sql (ticket 2237) — synthetic bulk seed'

-- Guard: require explicit allow
DO $$
BEGIN
  IF current_setting('minduel.perf_allow_bulk_seed', true) IS DISTINCT FROM 'true' THEN
    RAISE EXCEPTION
      'Refusing bulk account seed. SET minduel.perf_allow_bulk_seed = ''true'' on a non-production performance database only.'
      USING ERRCODE = '42501';
  END IF;
END $$;

CREATE SCHEMA IF NOT EXISTS minduel_perf;

COMMENT ON SCHEMA minduel_perf IS
  'Synthetic performance datasets only (KB §30). Not a source of production personal data.';

-- ---------------------------------------------------------------------------
-- Dimension / control tables
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS minduel_perf.seed_control (
  seed_name text PRIMARY KEY,
  target_accounts bigint NOT NULL,
  started_at timestamptz NOT NULL DEFAULT now(),
  completed_at timestamptz NULL,
  notes text NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS minduel_perf.assessment_version (
  id uuid PRIMARY KEY,
  code text NOT NULL UNIQUE,
  language char(2) NOT NULL CHECK (language IN ('en', 'ar')),
  vector_version text NOT NULL,
  algorithm_version text NOT NULL,
  item_count int NOT NULL DEFAULT 100 CHECK (item_count = 100),
  synthetic boolean NOT NULL DEFAULT true
);

CREATE TABLE IF NOT EXISTS minduel_perf.account (
  id uuid PRIMARY KEY,
  sequential_id bigint NOT NULL UNIQUE,
  status text NOT NULL CHECK (status IN (
    'ACTIVE', 'RESTRICTED', 'SUSPENDED', 'BANNED', 'DELETION_PENDING', 'DELETED'
  )),
  language char(2) NOT NULL CHECK (language IN ('en', 'ar')),
  created_at timestamptz NOT NULL,
  updated_at timestamptz NOT NULL,
  synthetic boolean NOT NULL DEFAULT true,
  email_synthetic text NOT NULL,
  CONSTRAINT ck_account_email_synthetic CHECK (email_synthetic LIKE '%@minduel.perf.invalid')
);

CREATE TABLE IF NOT EXISTS minduel_perf.device (
  id uuid PRIMARY KEY,
  account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  platform text NOT NULL CHECK (platform IN ('ANDROID', 'OTHER')),
  created_at timestamptz NOT NULL
);

CREATE TABLE IF NOT EXISTS minduel_perf.session (
  id uuid PRIMARY KEY,
  account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  device_id uuid NOT NULL REFERENCES minduel_perf.device (id),
  issued_at timestamptz NOT NULL,
  expires_at timestamptz NOT NULL,
  revoked_at timestamptz NULL,
  refresh_token_hash bytea NOT NULL,
  CONSTRAINT ck_session_expiry CHECK (expires_at > issued_at)
);

CREATE TABLE IF NOT EXISTS minduel_perf.participant_profile (
  account_id uuid PRIMARY KEY REFERENCES minduel_perf.account (id),
  alias text NOT NULL,
  alias_canonical text NOT NULL UNIQUE,
  language char(2) NOT NULL CHECK (language IN ('en', 'ar')),
  country_band text NULL,
  education_band text NULL,
  has_bio boolean NOT NULL DEFAULT false,
  avatar_bucket smallint NOT NULL CHECK (avatar_bucket BETWEEN 0 AND 31),
  version bigint NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS minduel_perf.affinity_vector (
  id uuid PRIMARY KEY,
  account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  assessment_version_id uuid NOT NULL REFERENCES minduel_perf.assessment_version (id),
  vector_version text NOT NULL,
  algorithm_version text NOT NULL,
  -- 32 dimensions in [-1,1] stored as real[] for portability without pgvector requirement
  values real[] NOT NULL,
  confidence_values real[] NOT NULL,
  matching_enabled boolean NOT NULL,
  created_at timestamptz NOT NULL,
  superseded_at timestamptz NULL,
  CONSTRAINT uq_affinity_current UNIQUE (account_id), -- one current vector in this seed model
  CONSTRAINT ck_values_32 CHECK (cardinality(values) = 32),
  CONSTRAINT ck_confidence_32 CHECK (cardinality(confidence_values) = 32)
);

CREATE TABLE IF NOT EXISTS minduel_perf.history_summary (
  account_id uuid PRIMARY KEY REFERENCES minduel_perf.account (id),
  completed_battles int NOT NULL CHECK (completed_battles >= 0),
  cancelled_battles int NOT NULL CHECK (cancelled_battles >= 0),
  wins int NOT NULL CHECK (wins >= 0),
  losses int NOT NULL CHECK (losses >= 0),
  ties int NOT NULL CHECK (ties >= 0),
  last_battle_at timestamptz NULL,
  experience_total numeric(8,2) NOT NULL DEFAULT 0
    CHECK (experience_total >= 0 AND experience_total <= 1000)
);

CREATE INDEX IF NOT EXISTS idx_perf_account_status_lang
  ON minduel_perf.account (status, language);
CREATE INDEX IF NOT EXISTS idx_perf_account_created
  ON minduel_perf.account (created_at);
CREATE INDEX IF NOT EXISTS idx_perf_session_account_expires
  ON minduel_perf.session (account_id, expires_at);
CREATE INDEX IF NOT EXISTS idx_perf_profile_language
  ON minduel_perf.participant_profile (language);
CREATE INDEX IF NOT EXISTS idx_perf_vector_matching
  ON minduel_perf.affinity_vector (matching_enabled)
  WHERE superseded_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_perf_history_completed
  ON minduel_perf.history_summary (completed_battles);

-- ---------------------------------------------------------------------------
-- Parameters
-- ---------------------------------------------------------------------------

DO $$
DECLARE
  target bigint := COALESCE(
    NULLIF(current_setting('minduel.perf_account_target', true), '')::bigint,
    1000000
  );
BEGIN
  IF target < 1 OR target > 5000000 THEN
    RAISE EXCEPTION 'minduel.perf_account_target out of range (1..5000000): %', target;
  END IF;
  PERFORM set_config('minduel.perf_account_target_effective', target::text, false);
  INSERT INTO minduel_perf.seed_control (seed_name, target_accounts, notes)
  VALUES (
    'accounts_v1',
    target,
    'KB §30.1 envelope seed; synthetic only'
  )
  ON CONFLICT (seed_name) DO UPDATE
    SET target_accounts = EXCLUDED.target_accounts,
        started_at = now(),
        completed_at = NULL,
        notes = EXCLUDED.notes;
  RAISE NOTICE 'Seeding % synthetic accounts into minduel_perf', target;
END $$;

-- Assessment versions (EN/AR) — 100 binary items, 32-dim vectors (D-005/D-006)
INSERT INTO minduel_perf.assessment_version (
  id, code, language, vector_version, algorithm_version, item_count, synthetic
) VALUES
  ('a0000000-0000-4000-8000-0000000000e1', 'ACP-1-EN', 'en', 'AV-1', 'ALG-1', 100, true),
  ('a0000000-0000-4000-8000-0000000000a1', 'ACP-1-AR', 'ar', 'AV-1', 'ALG-1', 100, true)
ON CONFLICT (id) DO NOTHING;

-- ---------------------------------------------------------------------------
-- Pure helpers
-- ---------------------------------------------------------------------------

CREATE OR REPLACE FUNCTION minduel_perf.uuid_from_int(namespace text, n bigint)
RETURNS uuid
LANGUAGE sql
IMMUTABLE
AS $$
  SELECT (
    substr(md5(namespace || ':' || n::text), 1, 8) || '-' ||
    substr(md5(namespace || ':' || n::text), 9, 4) || '-' ||
    '4' || substr(md5(namespace || ':' || n::text), 14, 3) || '-' ||
    '8' || substr(md5(namespace || ':' || n::text), 18, 3) || '-' ||
    substr(md5(namespace || ':' || n::text), 21, 12)
  )::uuid;
$$;

CREATE OR REPLACE FUNCTION minduel_perf.status_for(n bigint)
RETURNS text
LANGUAGE sql
IMMUTABLE
AS $$
  SELECT CASE (n % 100)
    WHEN 0 THEN 'DELETED'
    WHEN 1 THEN 'DELETION_PENDING'
    WHEN 2 THEN 'BANNED'
    WHEN 3 THEN 'SUSPENDED'
    WHEN 4 THEN 'RESTRICTED'
    ELSE 'ACTIVE'
  END;
$$;

-- Language mix ~70% en / 30% ar (representative bilingual launch)
CREATE OR REPLACE FUNCTION minduel_perf.language_for(n bigint)
RETURNS char(2)
LANGUAGE sql
IMMUTABLE
AS $$
  SELECT CASE WHEN (n % 10) < 7 THEN 'en' ELSE 'ar' END;
$$;

-- History distribution (long-tail): many with 0, some with few, rare power users
CREATE OR REPLACE FUNCTION minduel_perf.completed_battles_for(n bigint)
RETURNS int
LANGUAGE sql
IMMUTABLE
AS $$
  SELECT CASE
    WHEN (n % 100) < 45 THEN 0
    WHEN (n % 100) < 75 THEN (n % 5)::int
    WHEN (n % 100) < 90 THEN 5 + (n % 20)::int
    WHEN (n % 100) < 98 THEN 25 + (n % 50)::int
    ELSE 75 + (n % 200)::int
  END;
$$;

CREATE OR REPLACE FUNCTION minduel_perf.session_count_for(n bigint)
RETURNS int
LANGUAGE sql
IMMUTABLE
AS $$
  -- 0–3 sessions; ~15% with none (revoked / never logged in recently)
  SELECT CASE
    WHEN (n % 20) = 0 THEN 0
    WHEN (n % 5) = 0 THEN 3
    WHEN (n % 3) = 0 THEN 2
    ELSE 1
  END;
$$;

CREATE OR REPLACE FUNCTION minduel_perf.vector32_for(n bigint)
RETURNS real[]
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
  vals real[] := ARRAY[]::real[];
  i int;
  v real;
BEGIN
  FOR i IN 0..31 LOOP
    -- Deterministic pseudo-random in [-1,1]
    v := (((n * 37 + i * 17) % 2001) - 1000)::real / 1000.0;
    vals := vals || v;
  END LOOP;
  RETURN vals;
END;
$$;

CREATE OR REPLACE FUNCTION minduel_perf.confidence32_for(n bigint)
RETURNS real[]
LANGUAGE plpgsql
IMMUTABLE
AS $$
DECLARE
  vals real[] := ARRAY[]::real[];
  i int;
  c real;
BEGIN
  FOR i IN 0..31 LOOP
    c := (50 + ((n + i * 3) % 51))::real / 100.0; -- [0.50, 1.00]
    vals := vals || c;
  END LOOP;
  RETURN vals;
END;
$$;

-- ---------------------------------------------------------------------------
-- Bulk seed in batches (avoids single huge transaction memory spike)
-- ---------------------------------------------------------------------------

DO $$
DECLARE
  target bigint := current_setting('minduel.perf_account_target_effective')::bigint;
  batch_size int := COALESCE(
    NULLIF(current_setting('minduel.perf_batch_size', true), '')::int,
    10000
  );
  lo bigint;
  hi bigint;
  t0 timestamptz := clock_timestamp();
BEGIN
  -- Idempotent re-seed: truncate dependent tables in FK order
  TRUNCATE minduel_perf.history_summary,
           minduel_perf.affinity_vector,
           minduel_perf.session,
           minduel_perf.participant_profile,
           minduel_perf.device,
           minduel_perf.account
    RESTART IDENTITY CASCADE;

  lo := 1;
  WHILE lo <= target LOOP
    hi := LEAST(lo + batch_size - 1, target);

    -- Accounts
    INSERT INTO minduel_perf.account (
      id, sequential_id, status, language, created_at, updated_at, synthetic, email_synthetic
    )
    SELECT
      minduel_perf.uuid_from_int('account', g),
      g,
      minduel_perf.status_for(g),
      minduel_perf.language_for(g),
      timestamptz '2024-01-01 00:00:00+00' + ((g % 700) || ' days')::interval
        + ((g % 86400) || ' seconds')::interval,
      timestamptz '2024-01-01 00:00:00+00' + ((g % 700) || ' days')::interval
        + ((g % 86400) || ' seconds')::interval,
      true,
      'user' || g::text || '.' || minduel_perf.language_for(g) || '@minduel.perf.invalid'
    FROM generate_series(lo, hi) AS g;

    -- Devices (one primary device per account)
    INSERT INTO minduel_perf.device (id, account_id, platform, created_at)
    SELECT
      minduel_perf.uuid_from_int('device', g),
      minduel_perf.uuid_from_int('account', g),
      'ANDROID',
      timestamptz '2024-01-01 00:00:00+00' + ((g % 700) || ' days')::interval
    FROM generate_series(lo, hi) AS g;

    -- Sessions (0–3)
    INSERT INTO minduel_perf.session (
      id, account_id, device_id, issued_at, expires_at, revoked_at, refresh_token_hash
    )
    SELECT
      minduel_perf.uuid_from_int('session:' || s::text, g),
      minduel_perf.uuid_from_int('account', g),
      minduel_perf.uuid_from_int('device', g),
      now() - ((s * 7 + g % 30) || ' days')::interval,
      now() + ((30 - s) || ' days')::interval,
      CASE WHEN s = 3 THEN now() - interval '1 day' ELSE NULL END,
      decode(md5('syn-refresh-' || g::text || '-' || s::text), 'hex')
    FROM generate_series(lo, hi) AS g
    CROSS JOIN LATERAL generate_series(
      1,
      minduel_perf.session_count_for(g)
    ) AS s;

    -- Profiles
    INSERT INTO minduel_perf.participant_profile (
      account_id, alias, alias_canonical, language,
      country_band, education_band, has_bio, avatar_bucket, version
    )
    SELECT
      minduel_perf.uuid_from_int('account', g),
      'SynPlayer' || g::text,
      'synplayer' || g::text,
      minduel_perf.language_for(g),
      CASE (g % 5)
        WHEN 0 THEN NULL
        WHEN 1 THEN 'BAND_A'
        WHEN 2 THEN 'BAND_B'
        WHEN 3 THEN 'BAND_C'
        ELSE 'BAND_D'
      END,
      CASE (g % 4)
        WHEN 0 THEN NULL
        WHEN 1 THEN 'EDU_1'
        WHEN 2 THEN 'EDU_2'
        ELSE 'EDU_3'
      END,
      (g % 3) = 0,
      (g % 32)::smallint,
      0
    FROM generate_series(lo, hi) AS g;

    -- Affinity vectors (current only) — skip for DELETED accounts matching_enabled false often
    INSERT INTO minduel_perf.affinity_vector (
      id, account_id, assessment_version_id, vector_version, algorithm_version,
      values, confidence_values, matching_enabled, created_at, superseded_at
    )
    SELECT
      minduel_perf.uuid_from_int('vector', g),
      minduel_perf.uuid_from_int('account', g),
      CASE minduel_perf.language_for(g)
        WHEN 'ar' THEN 'a0000000-0000-4000-8000-0000000000a1'::uuid
        ELSE 'a0000000-0000-4000-8000-0000000000e1'::uuid
      END,
      'AV-1',
      'ALG-1',
      minduel_perf.vector32_for(g),
      minduel_perf.confidence32_for(g),
      minduel_perf.status_for(g) = 'ACTIVE' AND (g % 17) <> 0,
      timestamptz '2024-06-01 00:00:00+00' + ((g % 200) || ' days')::interval,
      NULL
    FROM generate_series(lo, hi) AS g
    WHERE minduel_perf.status_for(g) <> 'DELETED';

    -- History summary distributions
    INSERT INTO minduel_perf.history_summary (
      account_id, completed_battles, cancelled_battles, wins, losses, ties,
      last_battle_at, experience_total
    )
    SELECT
      minduel_perf.uuid_from_int('account', g),
      c,
      (g % 4)::int,
      LEAST(c, (c * 4 / 10)),
      LEAST(c - LEAST(c, (c * 4 / 10)), (c * 4 / 10)),
      GREATEST(0, c - LEAST(c, (c * 4 / 10)) - LEAST(c - LEAST(c, (c * 4 / 10)), (c * 4 / 10))),
      CASE WHEN c = 0 THEN NULL
           ELSE now() - ((g % 120) || ' days')::interval END,
      LEAST(1000::numeric, round((LEAST(c, (c * 4 / 10)) * 0.85)::numeric, 2))
    FROM generate_series(lo, hi) AS g
    CROSS JOIN LATERAL (SELECT minduel_perf.completed_battles_for(g) AS c) h;

    RAISE NOTICE 'Batch %–% done (elapsed %)', lo, hi, clock_timestamp() - t0;
    lo := hi + 1;
  END LOOP;

  UPDATE minduel_perf.seed_control
     SET completed_at = now(),
         notes = notes || format(' | completed in %s', clock_timestamp() - t0)
   WHERE seed_name = 'accounts_v1';
END $$;

-- ---------------------------------------------------------------------------
-- Verification views / counts (operators record these as evidence)
-- ---------------------------------------------------------------------------

CREATE OR REPLACE VIEW minduel_perf.v_seed_account_stats AS
SELECT
  count(*) AS accounts,
  count(*) FILTER (WHERE status = 'ACTIVE') AS active_accounts,
  count(*) FILTER (WHERE language = 'en') AS en_accounts,
  count(*) FILTER (WHERE language = 'ar') AS ar_accounts
FROM minduel_perf.account;

CREATE OR REPLACE VIEW minduel_perf.v_seed_session_stats AS
SELECT
  count(*) AS sessions,
  count(DISTINCT account_id) AS accounts_with_session,
  round(avg(cnt), 3) AS avg_sessions_per_account_with_any
FROM (
  SELECT account_id, count(*) AS cnt
  FROM minduel_perf.session
  GROUP BY account_id
) s;

CREATE OR REPLACE VIEW minduel_perf.v_seed_history_stats AS
SELECT
  count(*) FILTER (WHERE completed_battles = 0) AS hist_0,
  count(*) FILTER (WHERE completed_battles BETWEEN 1 AND 4) AS hist_1_4,
  count(*) FILTER (WHERE completed_battles BETWEEN 5 AND 24) AS hist_5_24,
  count(*) FILTER (WHERE completed_battles BETWEEN 25 AND 74) AS hist_25_74,
  count(*) FILTER (WHERE completed_battles >= 75) AS hist_75_plus,
  round(avg(completed_battles), 3) AS avg_completed,
  round(avg(experience_total), 3) AS avg_xp
FROM minduel_perf.history_summary;

CREATE OR REPLACE VIEW minduel_perf.v_seed_vector_stats AS
SELECT
  count(*) AS vectors,
  count(*) FILTER (WHERE matching_enabled) AS matching_enabled,
  count(*) FILTER (WHERE vector_version = 'AV-1') AS av1,
  count(*) FILTER (WHERE cardinality(values) = 32) AS dim32_ok
FROM minduel_perf.affinity_vector;

\echo 'Seed complete. Sample verification queries:'
\echo '  SELECT * FROM minduel_perf.v_seed_account_stats;'
\echo '  SELECT * FROM minduel_perf.v_seed_session_stats;'
\echo '  SELECT * FROM minduel_perf.v_seed_history_stats;'
\echo '  SELECT * FROM minduel_perf.v_seed_vector_stats;'
\echo '  SELECT * FROM minduel_perf.seed_control;'
