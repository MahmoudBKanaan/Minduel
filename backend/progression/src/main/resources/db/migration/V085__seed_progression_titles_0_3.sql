-- Seed progression titles index 0..3 (tickets 1328 / 1330 / 1332 / 1334).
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
        0,
        'STARTER',
        0.00,
        99.99,
        'Starter',
        'مبتدئ',
        'progression.title.en.starter',
        'progression.title.ar.starter',
        'PENDING_PROFESSIONAL_REVIEW'
    ),
    (
        1,
        'EXPLORER',
        100.00,
        199.99,
        'Explorer',
        'مستكشف',
        'progression.title.en.explorer',
        'progression.title.ar.explorer',
        'PENDING_PROFESSIONAL_REVIEW'
    ),
    (
        2,
        'CONVERSATIONALIST',
        200.00,
        299.99,
        'Conversationalist',
        'محاور',
        'progression.title.en.conversationalist',
        'progression.title.ar.conversationalist',
        'PENDING_PROFESSIONAL_REVIEW'
    ),
    (
        3,
        'CHALLENGER',
        300.00,
        399.99,
        'Challenger',
        'متحدٍ',
        'progression.title.en.challenger',
        'progression.title.ar.challenger',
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
