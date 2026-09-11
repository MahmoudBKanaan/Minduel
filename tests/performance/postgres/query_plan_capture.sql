-- =============================================================================
-- Launch-critical query plan capture (ticket 2246)
-- KB §30.5 PostgreSQL: query plans, index selectivity, buffers, WAL
-- =============================================================================
--
-- Captures EXPLAIN (ANALYZE, BUFFERS, WAL, FORMAT JSON) for every launch-critical
-- query class. Intended for staging/perf databases with synthetic cardinality
-- (generate_accounts / catalogue / history). NOT for production without
-- ALLOW-style change control.
--
-- Usage:
--   psql "$PERF_DATABASE_URL" -v ON_ERROR_STOP=1 \
--     -c "SELECT set_config('minduel.perf_allow_plan_capture','true',false);" \
--     -f tests/performance/postgres/query_plan_capture.sql
--
-- Evidence: build/evidence/performance/postgres/query-plans/
-- =============================================================================

\echo 'Minduel query_plan_capture.sql (ticket 2246)'

DO $$
BEGIN
  IF current_setting('minduel.perf_allow_plan_capture', true) IS DISTINCT FROM 'true' THEN
    RAISE EXCEPTION
      'Refusing plan capture. SET minduel.perf_allow_plan_capture = ''true'' on a performance/staging database only.';
  END IF;
END $$;

CREATE SCHEMA IF NOT EXISTS minduel_perf;

CREATE TABLE IF NOT EXISTS minduel_perf.query_plan_capture (
  id bigserial PRIMARY KEY,
  query_id text NOT NULL,
  query_class text NOT NULL,
  captured_at timestamptz NOT NULL DEFAULT now(),
  plan_json jsonb NOT NULL,
  notes text NOT NULL DEFAULT ''
);

CREATE INDEX IF NOT EXISTS idx_query_plan_capture_query_id
  ON minduel_perf.query_plan_capture (query_id, captured_at DESC);

-- Helper: run EXPLAIN and store JSON plan. Uses dynamic SQL carefully.
CREATE OR REPLACE FUNCTION minduel_perf.capture_plan(
  p_query_id text,
  p_query_class text,
  p_sql text,
  p_notes text DEFAULT ''
) RETURNS void
LANGUAGE plpgsql
AS $$
DECLARE
  j json;
BEGIN
  -- EXPLAIN must be prefixed; ANALYZE executes the statement (use SELECT-only / rollback-safe queries).
  EXECUTE 'EXPLAIN (ANALYZE, BUFFERS, WAL, FORMAT JSON) ' || p_sql INTO j;
  INSERT INTO minduel_perf.query_plan_capture (query_id, query_class, plan_json, notes)
  VALUES (p_query_id, p_query_class, j::jsonb, COALESCE(p_notes, ''));
END;
$$;

-- Prefer minduel_perf synthetic tables when present; fall back to documented probe shapes.
-- All statements below are read-only SELECT / EXPLAIN-safe.

-- ---------------------------------------------------------------------------
-- 1. Account / session lookups (auth, eligibility)
-- ---------------------------------------------------------------------------

DO $$
BEGIN
  IF to_regclass('minduel_perf.account') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'acct_by_status_lang',
      'identity',
      $q$SELECT id, status, language FROM minduel_perf.account
         WHERE status = 'ACTIVE' AND language = 'en' LIMIT 100$q$,
      'Active EN accounts sample'
    );
    PERFORM minduel_perf.capture_plan(
      'acct_by_id',
      'identity',
      $q$SELECT * FROM minduel_perf.account
         WHERE id = minduel_perf.uuid_from_int('account', 1)$q$,
      'Point lookup by primary key'
    );
  END IF;

  IF to_regclass('minduel_perf.session') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'session_by_account_expires',
      'identity',
      $q$SELECT id, account_id, expires_at FROM minduel_perf.session
         WHERE account_id = minduel_perf.uuid_from_int('account', 1)
         ORDER BY expires_at DESC LIMIT 5$q$,
      'Session family by account'
    );
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 2. Affinity vector / matching retrieval (pgvector path when available)
-- ---------------------------------------------------------------------------

DO $$
BEGIN
  IF to_regclass('minduel_perf.affinity_vector') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'vector_matching_enabled',
      'matchmaking',
      $q$SELECT account_id, matching_enabled FROM minduel_perf.affinity_vector
         WHERE matching_enabled = true AND superseded_at IS NULL LIMIT 200$q$,
      'Current matching-enabled vectors'
    );
  END IF;

  -- Production schema HNSW path (only if live minduel.affinity_vector exists with vector type)
  IF to_regclass('minduel.affinity_vector') IS NOT NULL THEN
    BEGIN
      PERFORM minduel_perf.capture_plan(
        'affinity_hnsw_ann_probe',
        'matchmaking',
        $q$SELECT account_id
           FROM minduel.affinity_vector
           WHERE superseded_at IS NULL AND matching_enabled = true
           ORDER BY values <=> (
             SELECT values FROM minduel.affinity_vector
             WHERE superseded_at IS NULL LIMIT 1
           )
           LIMIT 64$q$,
        'pgvector cosine ANN shortlist (requires extension vector)'
      );
    EXCEPTION WHEN OTHERS THEN
      INSERT INTO minduel_perf.query_plan_capture (query_id, query_class, plan_json, notes)
      VALUES (
        'affinity_hnsw_ann_probe',
        'matchmaking',
        jsonb_build_object('error', SQLERRM, 'skipped', true),
        'ANN probe skipped — extension or empty table'
      );
    END;
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 3. Catalogue list / search / detail
-- ---------------------------------------------------------------------------

DO $$
BEGIN
  IF to_regclass('minduel_perf.competition') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'catalogue_list_en',
      'catalogue',
      $q$SELECT version_id, title, difficulty, category
         FROM minduel_perf.competition
         WHERE language = 'en' AND lifecycle = 'APPROVED'
         ORDER BY slug LIMIT 20$q$,
      'Competition catalogue page'
    );
    PERFORM minduel_perf.capture_plan(
      'catalogue_search_title',
      'catalogue',
      $q$SELECT version_id, title FROM minduel_perf.competition
         WHERE language = 'en' AND title ILIKE '%PERF-comp-0001%'
         LIMIT 20$q$,
      'Title search'
    );
  END IF;

  IF to_regclass('minduel_perf.question') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'questions_by_competition',
      'catalogue',
      $q$SELECT version_id, ordinal, language FROM minduel_perf.question
         WHERE competition_version_id IN (
           SELECT version_id FROM minduel_perf.competition LIMIT 1
         )
         ORDER BY ordinal LIMIT 50$q$,
      'Questions for competition version'
    );
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 4. Queue / reservation / battle integrity
-- ---------------------------------------------------------------------------

DO $$
BEGIN
  IF to_regclass('minduel_perf.battle') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'battles_active',
      'battle',
      $q$SELECT id, state, current_round, sequence FROM minduel_perf.battle
         WHERE state IN ('ACTIVE', 'SCORING', 'LOBBY')
         ORDER BY created_at DESC LIMIT 100$q$,
      'Active battle scan'
    );
    PERFORM minduel_perf.capture_plan(
      'battle_by_id',
      'battle',
      $q$SELECT * FROM minduel_perf.battle
         WHERE id = minduel_perf.uuid_from_int('battle', 1)$q$,
      'Battle snapshot point lookup'
    );
  END IF;

  IF to_regclass('minduel_perf.peer_score') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'peer_scores_by_battle',
      'battle',
      $q$SELECT id, score, scorer_participant_id FROM minduel_perf.peer_score
         WHERE battle_id = minduel_perf.uuid_from_int('battle', 1)$q$,
      'Peer scores for battle (post-lock analytics shape)'
    );
  END IF;

  IF to_regclass('minduel_perf.battle_result') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'results_by_finalised',
      'battle',
      $q$SELECT battle_id, outcome, account_a_adjusted, account_b_adjusted
         FROM minduel_perf.battle_result
         ORDER BY finalised_at DESC LIMIT 50$q$,
      'Recent results'
    );
  END IF;

  IF to_regclass('minduel_perf.match_reservation') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'reservations_accepted',
      'matchmaking',
      $q$SELECT id, account_a_id, account_b_id, language FROM minduel_perf.match_reservation
         WHERE state = 'ACCEPTED' LIMIT 100$q$,
      'Accepted reservations'
    );
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 5. History, blocks, reports (privacy / safety)
-- ---------------------------------------------------------------------------

DO $$
BEGIN
  IF to_regclass('minduel_perf.history_summary') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'history_summary_page',
      'history',
      $q$SELECT account_id, completed_battles, experience_total
         FROM minduel_perf.history_summary
         WHERE completed_battles > 0
         ORDER BY last_battle_at DESC NULLS LAST
         LIMIT 20$q$,
      'History pagination shape'
    );
  END IF;

  IF to_regclass('minduel_perf.block_edge') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'blocks_active_by_blocker',
      'safety',
      $q$SELECT blocked_account_id FROM minduel_perf.block_edge
         WHERE blocker_account_id = minduel_perf.uuid_from_int('account', 1)
           AND removed_at IS NULL$q$,
      'Active blocks for participant'
    );
  END IF;

  IF to_regclass('minduel_perf.report') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'reports_open_queue',
      'safety',
      $q$SELECT id, severity, status, created_at FROM minduel_perf.report
         WHERE status IN ('SUBMITTED', 'TRIAGED', 'INVESTIGATING')
         ORDER BY created_at ASC LIMIT 50$q$,
      'Moderation open queue'
    );
  END IF;
END $$;

-- ---------------------------------------------------------------------------
-- 6. Progression / experience (cap integrity reads)
-- ---------------------------------------------------------------------------

DO $$
BEGIN
  IF to_regclass('minduel_perf.history_summary') IS NOT NULL THEN
    PERFORM minduel_perf.capture_plan(
      'xp_near_cap',
      'progression',
      $q$SELECT account_id, experience_total FROM minduel_perf.history_summary
         WHERE experience_total >= 900
         ORDER BY experience_total DESC LIMIT 50$q$,
      'Accounts near XP cap 1000'
    );
  END IF;
END $$;

-- Export helper view for operators
CREATE OR REPLACE VIEW minduel_perf.v_latest_query_plans AS
SELECT DISTINCT ON (query_id)
  query_id,
  query_class,
  captured_at,
  plan_json,
  notes
FROM minduel_perf.query_plan_capture
ORDER BY query_id, captured_at DESC;

\echo 'Plan capture complete. Review:'
\echo '  SELECT query_id, query_class, captured_at FROM minduel_perf.v_latest_query_plans ORDER BY query_class, query_id;'
\echo '  -- Full JSON: SELECT plan_json FROM minduel_perf.query_plan_capture WHERE query_id = ''...'';
