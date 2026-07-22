-- Seed progression titles index 4..6 (tickets 1336 / 1338 / 1340).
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
        4,
        'THINKER',
        400.00,
        499.99,
        'Thinker',
        'مفكر',
        'progression.title.en.thinker',
        'progression.title.ar.thinker',
        'PENDING_PROFESSIONAL_REVIEW'
    ),
    (
        5,
        'STRATEGIST',
        500.00,
        599.99,
        'Strategist',
        'استراتيجي',
        'progression.title.en.strategist',
        'progression.title.ar.strategist',
        'PENDING_PROFESSIONAL_REVIEW'
    ),
    (
        6,
        'SCHOLAR',
        600.00,
        699.99,
        'Scholar',
        'باحث',
        'progression.title.en.scholar',
        'progression.title.ar.scholar',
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
