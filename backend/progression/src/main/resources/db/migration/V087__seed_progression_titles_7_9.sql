-- Seed progression titles index 7..9 (tickets 1342 / 1344 / 1346).
-- Arabic copy is provisional pending final professional review (KB Appendix B).

INSERT INTO minduel.progression_title (
    title_index,
    stable_key,
    experience_min,
    experience_max,
    english_label,
    arabic_label,
    localisation_key_en,
    localisation_key_ar,
    arabic_copy_status
) VALUES
    (
        7,
        'EXPERT_PLAYER',
        700.00,
        799.99,
        'Expert Player',
        'لاعب خبير',
        'progression.title.en.expert.player',
        'progression.title.ar.expert.player',
        'PENDING_PROFESSIONAL_REVIEW'
    ),
    (
        8,
        'CHAMPION',
        800.00,
        899.99,
        'Champion',
        'بطل',
        'progression.title.en.champion',
        'progression.title.ar.champion',
        'PENDING_PROFESSIONAL_REVIEW'
    ),
    (
        9,
        'MASTER_PLAYER',
        900.00,
        1000.00,
        'Master Player',
        'اللاعب المتمكن',
        'progression.title.en.master.player',
        'progression.title.ar.master.player',
        'PENDING_PROFESSIONAL_REVIEW'
    )
ON CONFLICT (title_index) DO UPDATE SET
    stable_key = EXCLUDED.stable_key,
    experience_min = EXCLUDED.experience_min,
    experience_max = EXCLUDED.experience_max,
    english_label = EXCLUDED.english_label,
    arabic_label = EXCLUDED.arabic_label,
    localisation_key_en = EXCLUDED.localisation_key_en,
    localisation_key_ar = EXCLUDED.localisation_key_ar,
    arabic_copy_status = EXCLUDED.arabic_copy_status;
