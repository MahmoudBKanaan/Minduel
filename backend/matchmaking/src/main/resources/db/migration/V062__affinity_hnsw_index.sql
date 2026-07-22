-- HNSW approximate nearest-neighbour index for current matching-enabled affinity vectors (KB §11.5).
-- Cosine distance operator class (vector_cosine_ops) aligns with confidence-weighted cosine ranking.
-- Exact pair scoring and hard filters always re-run after approximate shortlist retrieval.
--
-- Maintenance (ops):
--   * Prefer CONCURRENTLY for rebuilds outside transaction migrations when the table is large:
--       REINDEX INDEX CONCURRENTLY minduel.idx_affinity_vector_current_hnsw_cosine;
--   * Monitor index size and build time as vector volume grows; retune m / ef_construction only via
--     versioned change control after recall/latency evidence.
--   * Partial index covers only current (superseded_at IS NULL) matching-enabled rows so queue
--     retrieval does not scan historical supersessions.
--   * Do not drop this index without an approved rollback plan for approximate candidate retrieval.
--   * ANALYZE minduel.affinity_vector after bulk vector imports or major version switches.
--
-- Requires: CREATE EXTENSION vector (pgvector) — already applied in baseline extensions migration.

CREATE INDEX IF NOT EXISTS idx_affinity_vector_current_hnsw_cosine
    ON minduel.affinity_vector
    USING hnsw (values vector_cosine_ops)
    WITH (m = 16, ef_construction = 64)
    WHERE superseded_at IS NULL
      AND matching_enabled = true;

COMMENT ON INDEX minduel.idx_affinity_vector_current_hnsw_cosine IS
    'HNSW cosine index on current matching-enabled Affinity Vectors (32-d). '
    'Used only for approximate shortlists when partition size exceeds exact-scan threshold; '
    'exact pair score and hard filters are mandatory after retrieval. '
    'Maintenance: REINDEX INDEX CONCURRENTLY outside peak; ANALYZE after bulk loads; '
    'change m/ef_construction only through versioned config with recall evidence.';
