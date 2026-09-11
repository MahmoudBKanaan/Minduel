-- Completed synthetic history proves backup/restore preserves battle and privacy invariants.
BEGIN;

INSERT INTO minduel.match_reservation (
    id, account_a_id, account_b_id, mode, language, competition_version_id,
    algorithm_version, score_components, lease_version, reserved_at, expires_at,
    state, account_a_decision, account_b_decision
)
VALUES (
    md5('minduel-local-match-reservation:1')::uuid,
    '00000000-0000-4000-8000-000000000101'::uuid,
    '00000000-0000-4000-8000-000000000102'::uuid,
    'COMPETITION', 'en',
    md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
    'local-match-v1', '{"synthetic":true,"affinity":0.82}'::jsonb, 1,
    '2026-01-04T00:00:00Z', '2026-01-04T00:05:00Z',
    'RELEASED', 'ACCEPT', 'ACCEPT'
)
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.battle (
    id, match_reservation_id, language, competition_version_id, state,
    current_round, sequence, version, battle_rule_version, scoring_rule_version,
    progression_rule_version, created_at, started_at, completed_at
)
VALUES (
    md5('minduel-local-battle:1')::uuid,
    md5('minduel-local-match-reservation:1')::uuid,
    'en', md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
    'COMPLETED', 10, 1, 1, 'local-battle-v1', 'local-score-v1',
    'local-progression-v1', '2026-01-04T00:00:10Z', '2026-01-04T00:00:20Z',
    '2026-01-04T00:20:00Z'
)
ON CONFLICT (id) DO NOTHING;

WITH participants(account_id, seat, alias, avatar_key) AS (
    VALUES
        ('00000000-0000-4000-8000-000000000101'::uuid, 'A', 'Local Cedar', 'profile_avatar_a01'),
        ('00000000-0000-4000-8000-000000000102'::uuid, 'B', 'ندى محلية', 'profile_avatar_a02')
)
INSERT INTO minduel.battle_participant (
    id, battle_id, account_id, seat, public_alias_snapshot, avatar_snapshot,
    connected, joined_at, left_at
)
SELECT
    md5('minduel-local-battle-participant:' || seat)::uuid,
    md5('minduel-local-battle:1')::uuid, participant.account_id, participant.seat,
    participant.alias, avatar.id, false, '2026-01-04T00:00:15Z', '2026-01-04T00:20:00Z'
FROM participants participant
JOIN minduel.avatar avatar ON avatar.asset_key = participant.avatar_key AND avatar.version = 1
ON CONFLICT (battle_id, seat) DO NOTHING;

INSERT INTO minduel.question_set (
    id, battle_id, competition_version_id, protected_seed_reference,
    selection_version, formula_version, question_version_ids, created_at
)
SELECT
    md5('minduel-local-question-set:1')::uuid,
    md5('minduel-local-battle:1')::uuid,
    md5('minduel-local-competition-version:local-conversation-en:en')::uuid,
    encode(digest('minduel-local-protected-seed-reference-1', 'sha256'), 'hex'),
    'ten-question-local-v1', 'question-score-local-v1',
    array_agg(md5('minduel-local-question-version:en:' || ordinal)::uuid ORDER BY ordinal),
    '2026-01-04T00:00:16Z'
FROM generate_series(1, 10) ordinal
ON CONFLICT (battle_id) DO NOTHING;

INSERT INTO minduel.battle_round (
    id, battle_id, round_number, question_version_id, first_speaker_seat,
    state, started_at, completed_at
)
SELECT
    md5('minduel-local-battle-round:' || round_number)::uuid,
    md5('minduel-local-battle:1')::uuid,
    round_number,
    md5('minduel-local-question-version:en:' || round_number)::uuid,
    CASE WHEN round_number % 2 = 1 THEN 'A' ELSE 'B' END,
    'COMPLETED',
    '2026-01-04T00:00:20Z'::timestamptz + ((round_number - 1) * interval '2 minutes'),
    '2026-01-04T00:02:00Z'::timestamptz + ((round_number - 1) * interval '2 minutes')
FROM generate_series(1, 10) round_number
ON CONFLICT (battle_id, round_number) DO NOTHING;

WITH turns(round_number, ordinal, seat) AS (
    SELECT round_number, ordinal,
           CASE
               WHEN (round_number % 2 = 1 AND ordinal = 1) OR (round_number % 2 = 0 AND ordinal = 2)
                   THEN 'A'
               ELSE 'B'
           END
    FROM generate_series(1, 10) round_number
    CROSS JOIN generate_series(1, 2) ordinal
)
INSERT INTO minduel.answer_turn (
    id, battle_round_id, speaker_participant_id, ordinal, state,
    started_at, completed_at, timed_out
)
SELECT
    md5('minduel-local-answer-turn:' || turn.round_number || ':' || turn.ordinal)::uuid,
    md5('minduel-local-battle-round:' || turn.round_number)::uuid,
    md5('minduel-local-battle-participant:' || turn.seat)::uuid,
    turn.ordinal, 'COMPLETED',
    '2026-01-04T00:00:30Z'::timestamptz + ((turn.round_number - 1) * interval '2 minutes')
        + ((turn.ordinal - 1) * interval '40 seconds'),
    '2026-01-04T00:01:00Z'::timestamptz + ((turn.round_number - 1) * interval '2 minutes')
        + ((turn.ordinal - 1) * interval '40 seconds'),
    false
FROM turns turn
ON CONFLICT (battle_round_id, ordinal) DO NOTHING;

WITH scores(round_number, scorer_seat, recipient_seat, recipient_turn) AS (
    SELECT round_number, 'A', 'B', CASE WHEN round_number % 2 = 1 THEN 2 ELSE 1 END
    FROM generate_series(1, 10) round_number
    UNION ALL
    SELECT round_number, 'B', 'A', CASE WHEN round_number % 2 = 1 THEN 1 ELSE 2 END
    FROM generate_series(1, 10) round_number
)
INSERT INTO minduel.peer_score (
    id, battle_id, battle_round_id, answer_turn_id, scorer_participant_id,
    recipient_participant_id, score, client_command_id, submitted_at, locked_at, revealed_at
)
SELECT
    md5('minduel-local-peer-score:' || round_number || ':' || scorer_seat)::uuid,
    md5('minduel-local-battle:1')::uuid,
    md5('minduel-local-battle-round:' || round_number)::uuid,
    md5('minduel-local-answer-turn:' || round_number || ':' || recipient_turn)::uuid,
    md5('minduel-local-battle-participant:' || scorer_seat)::uuid,
    md5('minduel-local-battle-participant:' || recipient_seat)::uuid,
    CASE scorer_seat WHEN 'A' THEN 8 ELSE 7 END,
    md5('minduel-local-peer-score-command:' || round_number || ':' || scorer_seat)::uuid,
    '2026-01-04T00:01:30Z'::timestamptz + ((round_number - 1) * interval '2 minutes'),
    '2026-01-04T00:01:31Z'::timestamptz + ((round_number - 1) * interval '2 minutes'),
    '2026-01-04T00:01:40Z'::timestamptz + ((round_number - 1) * interval '2 minutes')
FROM scores
ON CONFLICT (battle_id, battle_round_id, scorer_participant_id) DO NOTHING;

WITH responses(round_number, scorer_seat, recipient_seat) AS (
    SELECT round_number, 'A', 'B' FROM generate_series(1, 10) round_number
    UNION ALL
    SELECT round_number, 'B', 'A' FROM generate_series(1, 10) round_number
)
INSERT INTO minduel.fairness_response (
    id, peer_score_id, recipient_participant_id, response, client_command_id,
    submitted_at, strike_generated
)
SELECT
    md5('minduel-local-fairness:' || round_number || ':' || scorer_seat)::uuid,
    md5('minduel-local-peer-score:' || round_number || ':' || scorer_seat)::uuid,
    md5('minduel-local-battle-participant:' || recipient_seat)::uuid,
    'FAIR',
    md5('minduel-local-fairness-command:' || round_number || ':' || scorer_seat)::uuid,
    '2026-01-04T00:01:45Z'::timestamptz + ((round_number - 1) * interval '2 minutes'),
    false
FROM responses
ON CONFLICT (peer_score_id) DO NOTHING;

INSERT INTO minduel.battle_result (
    id, battle_id, outcome, finalised_at, rule_version,
    account_a_raw, account_b_raw, account_a_strikes, account_b_strikes,
    account_a_penalty, account_b_penalty, account_a_adjusted, account_b_adjusted,
    winner_account_id
)
VALUES (
    md5('minduel-local-battle-result:1')::uuid,
    md5('minduel-local-battle:1')::uuid,
    'ACCOUNT_A_WIN', '2026-01-04T00:20:00Z', 'local-score-v1',
    80, 70, 0, 0, 0, 0, 80, 70,
    '00000000-0000-4000-8000-000000000101'::uuid
)
ON CONFLICT (battle_id) DO NOTHING;

-- A separate already-deleted synthetic account backs the irreversible tombstone fixture.
INSERT INTO minduel.account (id, status, created_at, updated_at, deletion_requested_at, deleted_at)
VALUES (
    '00000000-0000-4000-8000-000000000103'::uuid, 'DELETED',
    '2025-12-01T00:00:00Z', '2026-01-05T00:00:00Z',
    '2026-01-04T00:00:00Z', '2026-01-05T00:00:00Z'
)
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.privacy_request (
    id, account_id, type, status, requested_at, due_at, completed_at,
    retained_scope, version
)
VALUES (
    md5('minduel-local-privacy-request:deleted-1')::uuid,
    '00000000-0000-4000-8000-000000000103'::uuid,
    'DELETION', 'COMPLETED', '2026-01-04T00:00:00Z', '2026-01-20T00:00:00Z',
    '2026-01-05T00:00:00Z', '["minimal-deletion-tombstone"]'::jsonb, 1
)
ON CONFLICT (id) DO NOTHING;

INSERT INTO minduel.deletion_tombstone (
    id, account_hash, source_request_id, created_at, expires_at, reason
)
VALUES (
    md5('minduel-local-deletion-tombstone:1')::uuid,
    digest('minduel-local-deleted-account:00000000-0000-4000-8000-000000000103', 'sha256'),
    md5('minduel-local-privacy-request:deleted-1')::uuid,
    '2026-01-05T00:00:00Z', NULL, 'LOCAL_ACCEPTANCE_FIXTURE'
)
ON CONFLICT (account_hash) DO NOTHING;

INSERT INTO minduel.local_seed_manifest (fixture_id, description)
VALUES ('minduel-local-history-v1',
        'One completed ten-round battle with scores/fairness plus one irreversible deletion tombstone')
ON CONFLICT (fixture_id) DO UPDATE SET
    description = EXCLUDED.description,
    seed_version = EXCLUDED.seed_version,
    seed_hash = EXCLUDED.seed_hash,
    applied_at = '2026-01-01T00:00:00Z';

COMMIT;
