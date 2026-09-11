-- Complete result-domain parity and persist deduplicated operational safety alerts.
ALTER TABLE minduel.battle_result DROP CONSTRAINT ck_battle_result_outcome;
ALTER TABLE minduel.battle_result ADD CONSTRAINT ck_battle_result_outcome CHECK (
    outcome IN ('ACCOUNT_A_WIN', 'ACCOUNT_B_WIN', 'DRAW', 'NO_CONTEST', 'DOUBLE_DISQUALIFICATION')
);

ALTER TABLE minduel.battle_result DROP CONSTRAINT ck_battle_result_winner;
ALTER TABLE minduel.battle_result ADD CONSTRAINT ck_battle_result_winner CHECK (
    (outcome IN ('DRAW', 'NO_CONTEST', 'DOUBLE_DISQUALIFICATION') AND winner_account_id IS NULL)
    OR (outcome IN ('ACCOUNT_A_WIN', 'ACCOUNT_B_WIN') AND winner_account_id IS NOT NULL)
);
