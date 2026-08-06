-- =============================================================================
-- Minduel performance data: battle / score / result / block / report (ticket 2240)
-- KB §30.1 / §23 — representative history cardinalities under constraints
-- =============================================================================
--
-- PREREQUISITE: generate_accounts.sql has seeded minduel_perf.account (and related).
-- Optional: catalogue seed for competition_version references.
--
-- SAFETY
--   * Schema minduel_perf only
--   * Requires minduel.perf_allow_bulk_seed = 'true'
--   * Synthetic narratives only; no production report text
--   * Preserves constraint analogues: distinct pair seats, score 0–10,
--     adjusted = max(0, raw - penalty), winner rules, distinct block/report parties
--
-- SCALE (defaults, overridable via GUCs)
--   minduel.perf_history_battles   default 200000
--   minduel.perf_history_blocks    default 50000
--   minduel.perf_history_reports   default 20000
-- =============================================================================

\echo 'Minduel generate_history.sql (ticket 2240)'

DO $$
BEGIN
  IF current_setting('minduel.perf_allow_bulk_seed', true) IS DISTINCT FROM 'true' THEN
    RAISE EXCEPTION
      'Refusing history seed. SET minduel.perf_allow_bulk_seed = ''true'' on performance DB only.';
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.tables
                 WHERE table_schema = 'minduel_perf' AND table_name = 'account') THEN
    RAISE EXCEPTION 'minduel_perf.account missing — run generate_accounts.sql first';
  END IF;
  IF (SELECT count(*) FROM minduel_perf.account) < 2 THEN
    RAISE EXCEPTION 'Need at least 2 synthetic accounts for history seed';
  END IF;
END $$;

CREATE SCHEMA IF NOT EXISTS minduel_perf;

-- ---------------------------------------------------------------------------
-- Tables (constraint-preserving models for performance cardinality)
-- ---------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS minduel_perf.match_reservation (
  id uuid PRIMARY KEY,
  account_a_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  account_b_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  language char(2) NOT NULL CHECK (language IN ('en', 'ar')),
  competition_version_id uuid NULL,
  state text NOT NULL CHECK (state IN ('RESERVED', 'ACCEPTED', 'EXPIRED', 'RELEASED')),
  created_at timestamptz NOT NULL,
  CONSTRAINT ck_match_distinct CHECK (account_a_id <> account_b_id)
);

CREATE TABLE IF NOT EXISTS minduel_perf.battle (
  id uuid PRIMARY KEY,
  match_reservation_id uuid NOT NULL UNIQUE REFERENCES minduel_perf.match_reservation (id),
  language char(2) NOT NULL CHECK (language IN ('en', 'ar')),
  competition_version_id uuid NULL,
  state text NOT NULL CHECK (state IN ('LOBBY', 'ACTIVE', 'SCORING', 'COMPLETED', 'CANCELLED')),
  current_round int NOT NULL CHECK (current_round BETWEEN 0 AND 10),
  sequence bigint NOT NULL CHECK (sequence >= 0),
  battle_rule_version text NOT NULL,
  scoring_rule_version text NOT NULL,
  progression_rule_version text NOT NULL,
  created_at timestamptz NOT NULL,
  started_at timestamptz NULL,
  completed_at timestamptz NULL,
  CONSTRAINT ck_battle_started CHECK (started_at IS NULL OR started_at >= created_at),
  CONSTRAINT ck_battle_completed CHECK (
    completed_at IS NULL OR completed_at >= COALESCE(started_at, created_at)
  ),
  CONSTRAINT ck_battle_final_ts CHECK (
    state NOT IN ('COMPLETED', 'CANCELLED') OR completed_at IS NOT NULL
  )
);

CREATE TABLE IF NOT EXISTS minduel_perf.battle_participant (
  id uuid PRIMARY KEY,
  battle_id uuid NOT NULL REFERENCES minduel_perf.battle (id),
  account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  seat smallint NOT NULL CHECK (seat IN (0, 1)),
  CONSTRAINT uq_battle_seat UNIQUE (battle_id, seat),
  CONSTRAINT uq_battle_account UNIQUE (battle_id, account_id)
);

CREATE TABLE IF NOT EXISTS minduel_perf.battle_round (
  id uuid PRIMARY KEY,
  battle_id uuid NOT NULL REFERENCES minduel_perf.battle (id),
  round_no int NOT NULL CHECK (round_no BETWEEN 1 AND 10),
  question_version_id uuid NULL,
  completed boolean NOT NULL DEFAULT false,
  CONSTRAINT uq_battle_round UNIQUE (battle_id, round_no)
);

CREATE TABLE IF NOT EXISTS minduel_perf.peer_score (
  id uuid PRIMARY KEY,
  battle_id uuid NOT NULL REFERENCES minduel_perf.battle (id),
  battle_round_id uuid NOT NULL REFERENCES minduel_perf.battle_round (id),
  scorer_participant_id uuid NOT NULL REFERENCES minduel_perf.battle_participant (id),
  recipient_participant_id uuid NOT NULL REFERENCES minduel_perf.battle_participant (id),
  score smallint NOT NULL CHECK (score BETWEEN 0 AND 10),
  locked boolean NOT NULL DEFAULT true,
  CONSTRAINT uq_peer_score_round_scorer UNIQUE (battle_id, battle_round_id, scorer_participant_id),
  CONSTRAINT ck_peer_score_distinct CHECK (scorer_participant_id <> recipient_participant_id)
);

CREATE TABLE IF NOT EXISTS minduel_perf.battle_result (
  id uuid PRIMARY KEY,
  battle_id uuid NOT NULL UNIQUE REFERENCES minduel_perf.battle (id),
  outcome text NOT NULL CHECK (outcome IN (
    'ACCOUNT_A_WIN', 'ACCOUNT_B_WIN', 'DRAW', 'NO_CONTEST'
  )),
  finalised_at timestamptz NOT NULL,
  rule_version text NOT NULL,
  account_a_raw smallint NOT NULL CHECK (account_a_raw BETWEEN 0 AND 100),
  account_b_raw smallint NOT NULL CHECK (account_b_raw BETWEEN 0 AND 100),
  account_a_strikes smallint NOT NULL CHECK (account_a_strikes BETWEEN 0 AND 10),
  account_b_strikes smallint NOT NULL CHECK (account_b_strikes BETWEEN 0 AND 10),
  account_a_penalty smallint NOT NULL CHECK (account_a_penalty IN (0, 10)),
  account_b_penalty smallint NOT NULL CHECK (account_b_penalty IN (0, 10)),
  account_a_adjusted smallint NOT NULL CHECK (account_a_adjusted BETWEEN 0 AND 100),
  account_b_adjusted smallint NOT NULL CHECK (account_b_adjusted BETWEEN 0 AND 100),
  winner_account_id uuid NULL REFERENCES minduel_perf.account (id),
  CONSTRAINT ck_result_adjustment CHECK (
    account_a_adjusted = GREATEST(0, account_a_raw - account_a_penalty)
    AND account_b_adjusted = GREATEST(0, account_b_raw - account_b_penalty)
  ),
  CONSTRAINT ck_result_winner CHECK (
    (outcome IN ('DRAW', 'NO_CONTEST') AND winner_account_id IS NULL)
    OR (outcome IN ('ACCOUNT_A_WIN', 'ACCOUNT_B_WIN') AND winner_account_id IS NOT NULL)
  )
);

CREATE TABLE IF NOT EXISTS minduel_perf.block_edge (
  id uuid PRIMARY KEY,
  blocker_account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  blocked_account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  context_type text NOT NULL CHECK (context_type IN ('BATTLE', 'REPORT', 'HISTORY')),
  context_id uuid NULL,
  created_at timestamptz NOT NULL,
  removed_at timestamptz NULL,
  CONSTRAINT ck_block_distinct CHECK (blocker_account_id <> blocked_account_id),
  CONSTRAINT ck_block_removed CHECK (removed_at IS NULL OR removed_at >= created_at)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_perf_block_active
  ON minduel_perf.block_edge (blocker_account_id, blocked_account_id)
  WHERE removed_at IS NULL;

CREATE TABLE IF NOT EXISTS minduel_perf.report (
  id uuid PRIMARY KEY,
  reporter_account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  target_account_id uuid NOT NULL REFERENCES minduel_perf.account (id),
  battle_id uuid NULL REFERENCES minduel_perf.battle (id),
  reason_code text NOT NULL,
  severity text NOT NULL CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
  status text NOT NULL CHECK (status IN (
    'SUBMITTED', 'TRIAGED', 'INVESTIGATING', 'RESOLVED', 'DISMISSED'
  )),
  synthetic boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL,
  CONSTRAINT ck_report_distinct CHECK (reporter_account_id <> target_account_id),
  CONSTRAINT ck_report_reason CHECK (length(btrim(reason_code)) BETWEEN 1 AND 60)
);

CREATE INDEX IF NOT EXISTS idx_perf_battle_state ON minduel_perf.battle (state, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_perf_peer_score_battle ON minduel_perf.peer_score (battle_id);
CREATE INDEX IF NOT EXISTS idx_perf_result_finalised ON minduel_perf.battle_result (finalised_at DESC);
CREATE INDEX IF NOT EXISTS idx_perf_report_status ON minduel_perf.report (status, severity, created_at);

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

-- ---------------------------------------------------------------------------
-- Parameters
-- ---------------------------------------------------------------------------

DO $$
DECLARE
  battles bigint := COALESCE(NULLIF(current_setting('minduel.perf_history_battles', true), '')::bigint, 200000);
  blocks bigint := COALESCE(NULLIF(current_setting('minduel.perf_history_blocks', true), '')::bigint, 50000);
  reports bigint := COALESCE(NULLIF(current_setting('minduel.perf_history_reports', true), '')::bigint, 20000);
  acct_count bigint;
BEGIN
  SELECT count(*) INTO acct_count FROM minduel_perf.account WHERE status = 'ACTIVE';
  IF acct_count < 100 THEN
    SELECT count(*) INTO acct_count FROM minduel_perf.account;
  END IF;
  IF acct_count < 2 THEN
    RAISE EXCEPTION 'insufficient accounts';
  END IF;
  PERFORM set_config('minduel.perf_history_battles_eff', battles::text, false);
  PERFORM set_config('minduel.perf_history_blocks_eff', blocks::text, false);
  PERFORM set_config('minduel.perf_history_reports_eff', reports::text, false);
  PERFORM set_config('minduel.perf_history_acct_count', acct_count::text, false);
  RAISE NOTICE 'History seed: battles=% blocks=% reports=% accounts=%',
    battles, blocks, reports, acct_count;
END $$;

-- ---------------------------------------------------------------------------
-- Truncate dependents
-- ---------------------------------------------------------------------------

TRUNCATE
  minduel_perf.report,
  minduel_perf.block_edge,
  minduel_perf.battle_result,
  minduel_perf.peer_score,
  minduel_perf.battle_round,
  minduel_perf.battle_participant,
  minduel_perf.battle,
  minduel_perf.match_reservation
RESTART IDENTITY CASCADE;

-- ---------------------------------------------------------------------------
-- Battles + participants + rounds + scores + results (batched)
-- ---------------------------------------------------------------------------

DO $$
DECLARE
  target bigint := current_setting('minduel.perf_history_battles_eff')::bigint;
  acct_count bigint := current_setting('minduel.perf_history_acct_count')::bigint;
  batch int := 5000;
  lo bigint;
  hi bigint;
  t0 timestamptz := clock_timestamp();
BEGIN
  lo := 1;
  WHILE lo <= target LOOP
    hi := LEAST(lo + batch - 1, target);

    -- Match reservations: pair sequential accounts with offset partner
    INSERT INTO minduel_perf.match_reservation (
      id, account_a_id, account_b_id, language, competition_version_id, state, created_at
    )
    SELECT
      minduel_perf.uuid_from_int('match', g),
      minduel_perf.uuid_from_int('account', 1 + ((g - 1) % acct_count)),
      minduel_perf.uuid_from_int('account', 1 + ((g + 997) % acct_count)),
      CASE WHEN g % 10 < 7 THEN 'en' ELSE 'ar' END,
      NULL,
      'ACCEPTED',
      timestamptz '2024-01-01 00:00:00+00' + ((g % 600) || ' days')::interval
    FROM generate_series(lo, hi) AS g
    WHERE minduel_perf.uuid_from_int('account', 1 + ((g - 1) % acct_count))
       <> minduel_perf.uuid_from_int('account', 1 + ((g + 997) % acct_count));

    INSERT INTO minduel_perf.battle (
      id, match_reservation_id, language, competition_version_id, state,
      current_round, sequence, battle_rule_version, scoring_rule_version,
      progression_rule_version, created_at, started_at, completed_at
    )
    SELECT
      minduel_perf.uuid_from_int('battle', g),
      minduel_perf.uuid_from_int('match', g),
      m.language,
      m.competition_version_id,
      CASE
        WHEN g % 20 = 0 THEN 'CANCELLED'
        WHEN g % 17 = 0 THEN 'ACTIVE'
        ELSE 'COMPLETED'
      END,
      CASE WHEN g % 20 = 0 THEN (g % 6)::int ELSE 10 END,
      100 + (g % 50),
      'BR-1', 'SR-1', 'PR-1',
      m.created_at,
      m.created_at + interval '30 seconds',
      CASE
        WHEN g % 17 = 0 THEN NULL
        ELSE m.created_at + interval '25 minutes'
      END
    FROM generate_series(lo, hi) AS g
    JOIN minduel_perf.match_reservation m ON m.id = minduel_perf.uuid_from_int('match', g);

    INSERT INTO minduel_perf.battle_participant (id, battle_id, account_id, seat)
    SELECT
      minduel_perf.uuid_from_int('bp:0', g),
      minduel_perf.uuid_from_int('battle', g),
      m.account_a_id,
      0
    FROM generate_series(lo, hi) AS g
    JOIN minduel_perf.match_reservation m ON m.id = minduel_perf.uuid_from_int('match', g);

    INSERT INTO minduel_perf.battle_participant (id, battle_id, account_id, seat)
    SELECT
      minduel_perf.uuid_from_int('bp:1', g),
      minduel_perf.uuid_from_int('battle', g),
      m.account_b_id,
      1
    FROM generate_series(lo, hi) AS g
    JOIN minduel_perf.match_reservation m ON m.id = minduel_perf.uuid_from_int('match', g);

    -- Rounds 1..R for completed/active battles (cap 10)
    INSERT INTO minduel_perf.battle_round (id, battle_id, round_no, question_version_id, completed)
    SELECT
      minduel_perf.uuid_from_int('bround:' || r::text, g),
      minduel_perf.uuid_from_int('battle', g),
      r,
      minduel_perf.uuid_from_int('qver', ((g + r) % 100000) + 1),
      b.state = 'COMPLETED' OR r < b.current_round
    FROM generate_series(lo, hi) AS g
    JOIN minduel_perf.battle b ON b.id = minduel_perf.uuid_from_int('battle', g)
    CROSS JOIN LATERAL generate_series(1, GREATEST(1, LEAST(10, b.current_round))) AS r
    WHERE b.state IN ('COMPLETED', 'ACTIVE', 'SCORING');

    -- Two peer scores per completed round (A scores B, B scores A)
    INSERT INTO minduel_perf.peer_score (
      id, battle_id, battle_round_id, scorer_participant_id, recipient_participant_id, score, locked
    )
    SELECT
      minduel_perf.uuid_from_int('ps:a:' || r.round_no::text, g),
      r.battle_id,
      r.id,
      minduel_perf.uuid_from_int('bp:0', g),
      minduel_perf.uuid_from_int('bp:1', g),
      (g + r.round_no) % 11,
      true
    FROM generate_series(lo, hi) AS g
    JOIN minduel_perf.battle b ON b.id = minduel_perf.uuid_from_int('battle', g)
    JOIN minduel_perf.battle_round r ON r.battle_id = b.id
    WHERE b.state = 'COMPLETED' AND r.completed;

    INSERT INTO minduel_perf.peer_score (
      id, battle_id, battle_round_id, scorer_participant_id, recipient_participant_id, score, locked
    )
    SELECT
      minduel_perf.uuid_from_int('ps:b:' || r.round_no::text, g),
      r.battle_id,
      r.id,
      minduel_perf.uuid_from_int('bp:1', g),
      minduel_perf.uuid_from_int('bp:0', g),
      (g * 3 + r.round_no) % 11,
      true
    FROM generate_series(lo, hi) AS g
    JOIN minduel_perf.battle b ON b.id = minduel_perf.uuid_from_int('battle', g)
    JOIN minduel_perf.battle_round r ON r.battle_id = b.id
    WHERE b.state = 'COMPLETED' AND r.completed;

    -- Results for COMPLETED battles only — constraint-preserving formulas
    INSERT INTO minduel_perf.battle_result (
      id, battle_id, outcome, finalised_at, rule_version,
      account_a_raw, account_b_raw,
      account_a_strikes, account_b_strikes,
      account_a_penalty, account_b_penalty,
      account_a_adjusted, account_b_adjusted,
      winner_account_id
    )
    SELECT
      minduel_perf.uuid_from_int('result', g),
      b.id,
      CASE
        WHEN adj_a > adj_b THEN 'ACCOUNT_A_WIN'
        WHEN adj_b > adj_a THEN 'ACCOUNT_B_WIN'
        ELSE 'DRAW'
      END,
      b.completed_at,
      'RR-1',
      raw_a, raw_b,
      strikes_a, strikes_b,
      pen_a, pen_b,
      adj_a, adj_b,
      CASE
        WHEN adj_a > adj_b THEN m.account_a_id
        WHEN adj_b > adj_a THEN m.account_b_id
        ELSE NULL
      END
    FROM generate_series(lo, hi) AS g
    JOIN minduel_perf.battle b ON b.id = minduel_perf.uuid_from_int('battle', g)
    JOIN minduel_perf.match_reservation m ON m.id = b.match_reservation_id
    CROSS JOIN LATERAL (
      SELECT
        LEAST(100, 40 + (g % 61))::smallint AS raw_a,
        LEAST(100, 40 + ((g * 7) % 61))::smallint AS raw_b,
        LEAST(10, (g % 6))::smallint AS strikes_a,
        LEAST(10, ((g * 3) % 6))::smallint AS strikes_b
    ) s
    CROSS JOIN LATERAL (
      SELECT
        CASE WHEN s.strikes_a >= 3 THEN 10 ELSE 0 END::smallint AS pen_a,
        CASE WHEN s.strikes_b >= 3 THEN 10 ELSE 0 END::smallint AS pen_b
    ) p
    CROSS JOIN LATERAL (
      SELECT
        GREATEST(0, s.raw_a - p.pen_a)::smallint AS adj_a,
        GREATEST(0, s.raw_b - p.pen_b)::smallint AS adj_b
    ) a
    WHERE b.state = 'COMPLETED' AND b.completed_at IS NOT NULL;

    RAISE NOTICE 'History battles batch %–% (elapsed %)', lo, hi, clock_timestamp() - t0;
    lo := hi + 1;
  END LOOP;
END $$;

-- ---------------------------------------------------------------------------
-- Blocks
-- ---------------------------------------------------------------------------

DO $$
DECLARE
  target bigint := current_setting('minduel.perf_history_blocks_eff')::bigint;
  acct_count bigint := current_setting('minduel.perf_history_acct_count')::bigint;
  batch int := 10000;
  lo bigint;
  hi bigint;
BEGIN
  lo := 1;
  WHILE lo <= target LOOP
    hi := LEAST(lo + batch - 1, target);
    INSERT INTO minduel_perf.block_edge (
      id, blocker_account_id, blocked_account_id, context_type, context_id, created_at, removed_at
    )
    SELECT
      minduel_perf.uuid_from_int('block', g),
      minduel_perf.uuid_from_int('account', 1 + ((g - 1) % acct_count)),
      minduel_perf.uuid_from_int('account', 1 + ((g + 12347) % acct_count)),
      (ARRAY['BATTLE', 'REPORT', 'HISTORY'])[1 + (g % 3)],
      CASE WHEN g % 2 = 0 THEN minduel_perf.uuid_from_int('battle', 1 + (g % GREATEST(1,
        COALESCE(NULLIF(current_setting('minduel.perf_history_battles_eff', true), '')::bigint, 1))))
           ELSE NULL END,
      now() - ((g % 400) || ' days')::interval,
      CASE WHEN g % 11 = 0 THEN now() - ((g % 50) || ' days')::interval ELSE NULL END
    FROM generate_series(lo, hi) AS g
    WHERE minduel_perf.uuid_from_int('account', 1 + ((g - 1) % acct_count))
       <> minduel_perf.uuid_from_int('account', 1 + ((g + 12347) % acct_count))
    ON CONFLICT DO NOTHING;
    -- Unique active pairs: skip conflicts by using ON CONFLICT on unique index — use exception-safe delete dups
    lo := hi + 1;
  END LOOP;

  -- Deduplicate active pairs if any slipped through without ON CONFLICT target
  DELETE FROM minduel_perf.block_edge b
  USING minduel_perf.block_edge b2
  WHERE b.removed_at IS NULL
    AND b2.removed_at IS NULL
    AND b.blocker_account_id = b2.blocker_account_id
    AND b.blocked_account_id = b2.blocked_account_id
    AND b.id > b2.id;
END $$;

-- ---------------------------------------------------------------------------
-- Reports (synthetic reason codes only)
-- ---------------------------------------------------------------------------

DO $$
DECLARE
  target bigint := current_setting('minduel.perf_history_reports_eff')::bigint;
  acct_count bigint := current_setting('minduel.perf_history_acct_count')::bigint;
  batch int := 5000;
  lo bigint;
  hi bigint;
  battle_count bigint;
BEGIN
  SELECT count(*) INTO battle_count FROM minduel_perf.battle;
  lo := 1;
  WHILE lo <= target LOOP
    hi := LEAST(lo + batch - 1, target);
    INSERT INTO minduel_perf.report (
      id, reporter_account_id, target_account_id, battle_id,
      reason_code, severity, status, synthetic, created_at
    )
    SELECT
      minduel_perf.uuid_from_int('report', g),
      minduel_perf.uuid_from_int('account', 1 + ((g - 1) % acct_count)),
      minduel_perf.uuid_from_int('account', 1 + ((g + 54321) % acct_count)),
      CASE WHEN battle_count > 0 AND g % 3 = 0
        THEN minduel_perf.uuid_from_int('battle', 1 + (g % battle_count))
        ELSE NULL END,
      (ARRAY[
        'SYNTHETIC_HARASSMENT',
        'SYNTHETIC_SPAM',
        'SYNTHETIC_ABUSE',
        'SYNTHETIC_OTHER'
      ])[1 + (g % 4)],
      (ARRAY['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'])[1 + (g % 4)],
      (ARRAY['SUBMITTED', 'TRIAGED', 'INVESTIGATING', 'RESOLVED', 'DISMISSED'])[1 + (g % 5)],
      true,
      now() - ((g % 300) || ' days')::interval
    FROM generate_series(lo, hi) AS g
    WHERE minduel_perf.uuid_from_int('account', 1 + ((g - 1) % acct_count))
       <> minduel_perf.uuid_from_int('account', 1 + ((g + 54321) % acct_count));
    lo := hi + 1;
  END LOOP;
END $$;

INSERT INTO minduel_perf.seed_control (seed_name, target_accounts, notes)
VALUES ('history_v1', 0, 'battles/scores/results/blocks/reports synthetic')
ON CONFLICT (seed_name) DO UPDATE
  SET completed_at = now(),
      notes = EXCLUDED.notes;

-- Verification
CREATE OR REPLACE VIEW minduel_perf.v_seed_history_cardinalities AS
SELECT
  (SELECT count(*) FROM minduel_perf.battle) AS battles,
  (SELECT count(*) FROM minduel_perf.battle WHERE state = 'COMPLETED') AS battles_completed,
  (SELECT count(*) FROM minduel_perf.peer_score) AS peer_scores,
  (SELECT count(*) FROM minduel_perf.battle_result) AS results,
  (SELECT count(*) FROM minduel_perf.block_edge) AS blocks,
  (SELECT count(*) FROM minduel_perf.block_edge WHERE removed_at IS NULL) AS blocks_active,
  (SELECT count(*) FROM minduel_perf.report) AS reports;

CREATE OR REPLACE VIEW minduel_perf.v_seed_result_constraint_check AS
SELECT count(*) AS violated_adjustments
FROM minduel_perf.battle_result
WHERE account_a_adjusted <> GREATEST(0, account_a_raw - account_a_penalty)
   OR account_b_adjusted <> GREATEST(0, account_b_raw - account_b_penalty);

\echo 'History seed complete. Check:'
\echo '  SELECT * FROM minduel_perf.v_seed_history_cardinalities;'
\echo '  SELECT * FROM minduel_perf.v_seed_result_constraint_check; -- expect 0'
