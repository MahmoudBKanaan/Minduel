package com.minduel.administration.application.content;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minduel.administration.application.AdminOperationContext;
import com.minduel.administration.application.PrivilegedAuditService;
import com.minduel.administration.security.AdminAuthorizationService;
import com.minduel.administration.security.AdminPermission;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** Authoritative administration of the catalogue tables served to participants. */
public class AdminContentWorkflowService {
    private static final int DIMENSIONS = 32;
    private final NamedParameterJdbcTemplate jdbc;
    private final AdminAuthorizationService authorization;
    private final PrivilegedAuditService audit;
    private final ObjectMapper mapper;
    private final Clock clock;

    public AdminContentWorkflowService(
            NamedParameterJdbcTemplate jdbc,
            AdminAuthorizationService authorization,
            PrivilegedAuditService audit,
            ObjectMapper mapper,
            Clock clock) {
        this.jdbc = jdbc;
        this.authorization = authorization;
        this.audit = audit;
        this.mapper = mapper;
        this.clock = clock;
    }

    @Transactional
    public Map<String, Object> createCompetitionDraft(AdminOperationContext context, CompetitionDraft draft) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        validateLanguage(draft.language());
        validateVector(draft.vector(), false);
        UUID competitionId = stableIdentity("competition", draft.stableKey());
        int version = nextVersion("competition_version", "competition_id", competitionId, draft.language());
        UUID versionId = UUID.randomUUID();
        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("kind", "competition");
        canonical.put("stableKey", draft.stableKey());
        canonical.put("version", version);
        canonical.put("language", draft.language());
        canonical.put("difficulty", draft.difficulty());
        canonical.put("durationMinutes", draft.durationMinutes());
        canonical.put("safetyClass", draft.safetyClass());
        canonical.put("localization", draft.localization());
        canonical.put("vector", draft.vector());
        canonical.put("algorithmVersion", draft.algorithmVersion());
        var values = new MapSqlParameterSource()
                .addValue("id", versionId)
                .addValue("competitionId", competitionId)
                .addValue("version", version)
                .addValue("language", draft.language())
                .addValue("difficulty", required(draft.difficulty(), 20, "difficulty"))
                .addValue("duration", positive(draft.durationMinutes(), "durationMinutes"))
                .addValue("safetyClass", required(draft.safetyClass(), 30, "safetyClass"))
                .addValue("contentHash", hash(canonical))
                .addValue("authorId", context.actor().administratorId());
        jdbc.update("""
                INSERT INTO minduel.competition_version (
                    id, competition_id, version, language, lifecycle, difficulty,
                    duration_minutes, safety_class, content_hash, author_id
                ) VALUES (
                    :id, :competitionId, :version, :language, 'DRAFT', :difficulty,
                    :duration, :safetyClass, :contentHash, :authorId
                )
                """, values);
        upsertCompetitionLocalization(versionId, draft.localization());
        upsertVector(
                "competition_vector",
                "competition_version_id",
                versionId,
                draft.vector(),
                false,
                draft.algorithmVersion());
        refreshHash(ContentKind.COMPETITION, versionId);
        Map<String, Object> after = competitionSnapshot(versionId);
        audit.write(
                context,
                "CONTENT_COMPETITION_DRAFT_CREATE",
                "COMPETITION_VERSION",
                versionId,
                null,
                after,
                "new governed competition draft");
        return after;
    }

    @Transactional
    public Map<String, Object> createQuestionDraft(AdminOperationContext context, QuestionDraft draft) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        validateLanguage(draft.language());
        validateVector(draft.affinityTarget(), draft.neutralTarget());
        UUID questionId = stableIdentity("question", draft.stableKey());
        int version = nextVersion("question_version", "question_id", questionId, draft.language());
        UUID versionId = UUID.randomUUID();
        Map<String, Object> canonical = new LinkedHashMap<>();
        canonical.put("kind", "question");
        canonical.put("stableKey", draft.stableKey());
        canonical.put("version", version);
        canonical.put("language", draft.language());
        canonical.put("difficulty", draft.difficulty());
        canonical.put("safetyClass", draft.safetyClass());
        canonical.put("scoringGuidance", draft.scoringGuidance());
        canonical.put("sourceRef", draft.sourceRef());
        canonical.put("licenceRef", draft.licenceRef());
        canonical.put("localization", draft.localization());
        canonical.put("affinityTarget", draft.affinityTarget());
        canonical.put("neutralTarget", draft.neutralTarget());
        var values = new MapSqlParameterSource()
                .addValue("id", versionId)
                .addValue("questionId", questionId)
                .addValue("version", version)
                .addValue("language", draft.language())
                .addValue("difficulty", required(draft.difficulty(), 20, "difficulty"))
                .addValue("safetyClass", required(draft.safetyClass(), 30, "safetyClass"))
                .addValue("scoringGuidance", required(draft.scoringGuidance(), 5000, "scoringGuidance"))
                .addValue("sourceRef", required(draft.sourceRef(), 255, "sourceRef"))
                .addValue("licenceRef", required(draft.licenceRef(), 255, "licenceRef"))
                .addValue("contentHash", hash(canonical))
                .addValue("authorId", context.actor().administratorId());
        jdbc.update("""
                INSERT INTO minduel.question_version (
                    id, question_id, version, language, lifecycle, difficulty, safety_class,
                    scoring_guidance, source_ref, licence_ref, content_hash, author_id
                ) VALUES (
                    :id, :questionId, :version, :language, 'DRAFT', :difficulty, :safetyClass,
                    :scoringGuidance, :sourceRef, :licenceRef, :contentHash, :authorId
                )
                """, values);
        upsertQuestionLocalization(versionId, draft.localization());
        upsertVector(
                "question_affinity_target",
                "question_version_id",
                versionId,
                draft.affinityTarget(),
                draft.neutralTarget(),
                draft.algorithmVersion());
        refreshHash(ContentKind.QUESTION, versionId);
        Map<String, Object> after = questionSnapshot(versionId);
        audit.write(
                context,
                "CONTENT_QUESTION_DRAFT_CREATE",
                "QUESTION_VERSION",
                versionId,
                null,
                after,
                "new governed question draft");
        return after;
    }

    @Transactional
    public Map<String, Object> updateCompetitionLocalization(
            AdminOperationContext context,
            UUID versionId,
            long expectedVersion,
            CompetitionLocalization localization,
            String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        Map<String, Object> before = competitionSnapshot(versionId);
        requireAuthorDraft(before, context);
        claimDraft(ContentKind.COMPETITION, versionId, context.actor().administratorId(), expectedVersion);
        upsertCompetitionLocalization(versionId, localization);
        refreshHash(ContentKind.COMPETITION, versionId);
        Map<String, Object> after = competitionSnapshot(versionId);
        audit.write(
                context,
                "CONTENT_COMPETITION_LOCALIZATION_UPDATE",
                "COMPETITION_VERSION",
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> updateCompetitionVector(
            AdminOperationContext context,
            UUID versionId,
            long expectedVersion,
            List<Double> vector,
            String algorithmVersion,
            String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        validateVector(vector, false);
        Map<String, Object> before = competitionSnapshot(versionId);
        requireAuthorDraft(before, context);
        claimDraft(ContentKind.COMPETITION, versionId, context.actor().administratorId(), expectedVersion);
        upsertVector("competition_vector", "competition_version_id", versionId, vector, false, algorithmVersion);
        refreshHash(ContentKind.COMPETITION, versionId);
        Map<String, Object> after = competitionSnapshot(versionId);
        audit.write(
                context,
                "CONTENT_COMPETITION_VECTOR_UPDATE",
                "COMPETITION_VERSION",
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> updateQuestionLocalization(
            AdminOperationContext context,
            UUID versionId,
            long expectedVersion,
            QuestionLocalization localization,
            String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        Map<String, Object> before = questionSnapshot(versionId);
        requireAuthorDraft(before, context);
        claimDraft(ContentKind.QUESTION, versionId, context.actor().administratorId(), expectedVersion);
        upsertQuestionLocalization(versionId, localization);
        refreshHash(ContentKind.QUESTION, versionId);
        Map<String, Object> after = questionSnapshot(versionId);
        audit.write(
                context,
                "CONTENT_QUESTION_LOCALIZATION_UPDATE",
                "QUESTION_VERSION",
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> updateQuestionTarget(
            AdminOperationContext context,
            UUID versionId,
            long expectedVersion,
            List<Double> target,
            boolean neutral,
            String algorithmVersion,
            String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        validateVector(target, neutral);
        Map<String, Object> before = questionSnapshot(versionId);
        requireAuthorDraft(before, context);
        claimDraft(ContentKind.QUESTION, versionId, context.actor().administratorId(), expectedVersion);
        upsertVector("question_affinity_target", "question_version_id", versionId, target, neutral, algorithmVersion);
        refreshHash(ContentKind.QUESTION, versionId);
        Map<String, Object> after = questionSnapshot(versionId);
        audit.write(
                context,
                "CONTENT_QUESTION_TARGET_UPDATE",
                "QUESTION_VERSION",
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> updateQuestionSource(
            AdminOperationContext context,
            UUID versionId,
            long expectedVersion,
            String sourceRef,
            String licenceRef,
            String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        Map<String, Object> before = questionSnapshot(versionId);
        requireAuthorDraft(before, context);
        int changed = jdbc.update(
                """
                UPDATE minduel.question_version
                   SET source_ref = :source, licence_ref = :licence, lock_version=lock_version+1
                 WHERE id = :id AND lifecycle = 'DRAFT' AND author_id = :actor
                   AND lock_version=:expectedVersion
                """,
                new MapSqlParameterSource()
                        .addValue("source", required(sourceRef, 255, "sourceRef"))
                        .addValue("licence", required(licenceRef, 255, "licenceRef"))
                        .addValue("id", versionId)
                        .addValue("actor", context.actor().administratorId())
                        .addValue("expectedVersion", expectedVersion));
        requireChanged(changed, "question source/licence version changed or update was rejected");
        refreshHash(ContentKind.QUESTION, versionId);
        Map<String, Object> after = questionSnapshot(versionId);
        audit.write(
                context,
                "CONTENT_QUESTION_SOURCE_UPDATE",
                "QUESTION_VERSION",
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> submitForReview(
            AdminOperationContext context, ContentKind kind, UUID versionId, long expectedVersion, String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_AUTHOR);
        Map<String, Object> before = snapshot(kind, versionId);
        requireAuthorDraft(before, context);
        transition(kind, versionId, expectedVersion, "DRAFT", "IN_REVIEW", null);
        Map<String, Object> after = snapshot(kind, versionId);
        audit.write(
                context,
                "CONTENT_REVIEW_SUBMIT",
                kind.objectType(),
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> approve(
            AdminOperationContext context, ContentKind kind, UUID versionId, long expectedVersion, String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_APPROVE);
        Map<String, Object> before = snapshot(kind, versionId);
        if (context.actor().administratorId().equals(before.get("authorId"))) {
            audit.outcome(context, "CONTENT_APPROVE", kind.objectType(), versionId, "WRITE", reason, "DENIED");
            throw new IllegalStateException("two-person control forbids an author approving their own content");
        }
        transition(
                kind,
                versionId,
                expectedVersion,
                "IN_REVIEW",
                "APPROVED",
                context.actor().administratorId());
        Map<String, Object> after = snapshot(kind, versionId);
        audit.write(
                context,
                "CONTENT_APPROVE",
                kind.objectType(),
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> activate(
            AdminOperationContext context, ContentKind kind, UUID versionId, long expectedVersion, String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_PUBLISH);
        Map<String, Object> before = snapshot(kind, versionId);
        String completeness = kind == ContentKind.COMPETITION
                ? "EXISTS (SELECT 1 FROM minduel.competition_localisation l WHERE l.competition_version_id = v.id) "
                        + "AND EXISTS (SELECT 1 FROM minduel.competition_vector x WHERE x.competition_version_id = v.id)"
                : "EXISTS (SELECT 1 FROM minduel.question_localisation l WHERE l.question_version_id = v.id) "
                        + "AND EXISTS (SELECT 1 FROM minduel.question_affinity_target x WHERE x.question_version_id = v.id)";
        int changed = jdbc.update(
                "UPDATE minduel." + kind.versionTable()
                        + " v SET lifecycle='ACTIVE', activated_at=:now, lock_version=lock_version+1 "
                        + "WHERE id=:id AND lifecycle IN ('APPROVED','SUSPENDED') AND approver_id IS NOT NULL AND "
                        + "lock_version=:expectedVersion AND " + completeness,
                new MapSqlParameterSource()
                        .addValue("id", versionId)
                        .addValue("now", java.sql.Timestamp.from(clock.instant()))
                        .addValue("expectedVersion", expectedVersion));
        requireChanged(changed, "content version changed or is not approved and complete for activation");
        Map<String, Object> after = snapshot(kind, versionId);
        audit.write(
                context,
                "CONTENT_ACTIVATE",
                kind.objectType(),
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public Map<String, Object> suspend(
            AdminOperationContext context, ContentKind kind, UUID versionId, long expectedVersion, String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_PUBLISH);
        return lifecycleChange(
                context, kind, versionId, expectedVersion, "ACTIVE", "SUSPENDED", "CONTENT_SUSPEND", reason);
    }

    @Transactional
    public Map<String, Object> retire(
            AdminOperationContext context, ContentKind kind, UUID versionId, long expectedVersion, String reason) {
        authorization.require(context.actor(), AdminPermission.CONTENT_PUBLISH);
        Map<String, Object> before = snapshot(kind, versionId);
        int changed = jdbc.update(
                "UPDATE minduel." + kind.versionTable()
                        + " SET lifecycle='RETIRED', lock_version=lock_version+1 WHERE id=:id "
                        + "AND lock_version=:expectedVersion AND lifecycle IN "
                        + "('DRAFT','IN_REVIEW','APPROVED','ACTIVE','SUSPENDED')",
                Map.of("id", versionId, "expectedVersion", expectedVersion));
        requireChanged(changed, "content version changed or cannot be retired from its current lifecycle");
        Map<String, Object> after = snapshot(kind, versionId);
        audit.write(
                context,
                "CONTENT_RETIRE",
                kind.objectType(),
                versionId,
                before,
                after,
                required(reason, 500, "changeReason"));
        return after;
    }

    @Transactional
    public List<Map<String, Object>> list(
            AdminOperationContext context, ContentKind kind, String lifecycle, int limit) {
        authorization.require(context.actor(), AdminPermission.CONTENT_READ);
        String normalizedLifecycle = lifecycle == null || lifecycle.isBlank()
                ? null
                : required(lifecycle, 20, "lifecycle").toUpperCase(Locale.ROOT);
        List<UUID> ids = jdbc.queryForList(
                "SELECT id FROM minduel." + kind.versionTable()
                        + " WHERE (CAST(:lifecycle AS varchar) IS NULL"
                        + " OR lifecycle=CAST(:lifecycle AS varchar))"
                        + " ORDER BY COALESCE(activated_at, CURRENT_TIMESTAMP) DESC, id DESC LIMIT :limit",
                new MapSqlParameterSource()
                        .addValue("lifecycle", normalizedLifecycle)
                        .addValue("limit", Math.max(1, Math.min(limit, 200))),
                UUID.class);
        List<Map<String, Object>> result =
                ids.stream().map(id -> snapshot(kind, id)).toList();
        audit.read(context, "CONTENT_VERSION_LIST", kind.objectType(), null);
        return result;
    }

    @Transactional
    public List<Map<String, Object>> assessmentPacks(AdminOperationContext context, int limit) {
        authorization.require(context.actor(), AdminPermission.CONTENT_READ);
        List<Map<String, Object>> result =
                jdbc.queryForList("""
                SELECT id, semantic_version, lifecycle, expected_items, algorithm_version,
                       trim(content_hash) AS content_hash, approved_by, published_at, created_at,
                       trim(language) AS language
                  FROM minduel.assessment_version
              ORDER BY created_at DESC LIMIT :limit
                """, Map.of("limit", Math.max(1, Math.min(limit, 200)))).stream()
                        .map(this::normalize)
                        .toList();
        audit.read(context, "ASSESSMENT_PACK_LIST", "ASSESSMENT_VERSION", null);
        return result;
    }

    @Transactional
    public List<Map<String, Object>> reviewQueue(AdminOperationContext context, int limit) {
        authorization.require(context.actor(), AdminPermission.CONTENT_READ);
        int bounded = Math.max(1, Math.min(limit, 200));
        List<Map<String, Object>> result = new ArrayList<>();
        result.addAll(listWithoutAudit(ContentKind.COMPETITION, "IN_REVIEW", bounded));
        result.addAll(listWithoutAudit(ContentKind.QUESTION, "IN_REVIEW", bounded));
        audit.read(context, "CONTENT_REVIEW_QUEUE", "CONTENT_VERSION", null);
        return result.stream().limit(bounded).toList();
    }

    private List<Map<String, Object>> listWithoutAudit(ContentKind kind, String lifecycle, int limit) {
        List<UUID> ids = jdbc.queryForList(
                "SELECT id FROM minduel." + kind.versionTable()
                        + " WHERE lifecycle=:lifecycle ORDER BY id DESC LIMIT :limit",
                Map.of("lifecycle", lifecycle, "limit", limit),
                UUID.class);
        return ids.stream().map(id -> snapshot(kind, id)).toList();
    }

    @Transactional
    public Map<String, Object> get(AdminOperationContext context, ContentKind kind, UUID versionId) {
        authorization.require(context.actor(), AdminPermission.CONTENT_READ);
        Map<String, Object> result = snapshot(kind, versionId);
        audit.read(context, "CONTENT_VERSION_READ", kind.objectType(), versionId);
        return result;
    }

    @Transactional
    public Map<String, Object> diff(
            AdminOperationContext context, ContentKind kind, UUID fromVersionId, UUID toVersionId) {
        authorization.require(context.actor(), AdminPermission.CONTENT_READ);
        Map<String, Object> before = snapshot(kind, fromVersionId);
        Map<String, Object> after = snapshot(kind, toVersionId);
        String identityKey = kind == ContentKind.COMPETITION ? "competitionId" : "questionId";
        if (!Objects.equals(before.get(identityKey), after.get(identityKey))) {
            throw new IllegalArgumentException("versions belong to different content identities");
        }
        List<String> changedFields = new ArrayList<>();
        for (String key : before.keySet()) {
            if (!Objects.deepEquals(before.get(key), after.get(key))) changedFields.add(key);
        }
        Map<String, Object> result =
                Map.of("kind", kind.name(), "from", before, "to", after, "changedFields", changedFields);
        audit.read(context, "CONTENT_VERSION_DIFF_READ", kind.objectType(), toVersionId);
        return result;
    }

    private Map<String, Object> lifecycleChange(
            AdminOperationContext context,
            ContentKind kind,
            UUID versionId,
            long expectedVersion,
            String expected,
            String target,
            String action,
            String reason) {
        Map<String, Object> before = snapshot(kind, versionId);
        transition(kind, versionId, expectedVersion, expected, target, null);
        Map<String, Object> after = snapshot(kind, versionId);
        audit.write(
                context, action, kind.objectType(), versionId, before, after, required(reason, 500, "changeReason"));
        return after;
    }

    private void transition(
            ContentKind kind, UUID id, long expectedVersion, String expected, String target, UUID approver) {
        String approval = approver == null ? "" : ", approver_id=:approver";
        var parameters = new MapSqlParameterSource()
                .addValue("id", id)
                .addValue("expected", expected)
                .addValue("expectedVersion", expectedVersion)
                .addValue("target", target)
                .addValue("approver", approver);
        int changed = jdbc.update(
                "UPDATE minduel." + kind.versionTable() + " SET lifecycle=:target, lock_version=lock_version+1"
                        + approval + " WHERE id=:id AND lifecycle=:expected AND lock_version=:expectedVersion"
                        + (approver == null ? "" : " AND author_id <> :approver"),
                parameters);
        requireChanged(changed, "illegal content lifecycle transition or two-person control violation");
    }

    private void claimDraft(ContentKind kind, UUID id, UUID actorId, long expectedVersion) {
        int changed = jdbc.update(
                "UPDATE minduel." + kind.versionTable()
                        + " SET lock_version=lock_version+1 WHERE id=:id AND lifecycle='DRAFT' "
                        + "AND author_id=:actor AND lock_version=:expectedVersion",
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("actor", actorId)
                        .addValue("expectedVersion", expectedVersion));
        requireChanged(changed, "content version changed or draft is no longer editable");
    }

    private UUID stableIdentity(String table, String stableKey) {
        String key = required(stableKey, 100, "stableKey");
        return jdbc.queryForObject(
                "INSERT INTO minduel." + table + " (id, stable_key) VALUES (:id, :key) "
                        + "ON CONFLICT (stable_key) DO UPDATE SET stable_key=EXCLUDED.stable_key RETURNING id",
                new MapSqlParameterSource().addValue("id", UUID.randomUUID()).addValue("key", key),
                UUID.class);
    }

    private int nextVersion(String table, String identityColumn, UUID identityId, String language) {
        Integer value = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version), 0) + 1 FROM minduel." + table + " WHERE " + identityColumn
                        + "=:identityId AND language=:language",
                new MapSqlParameterSource().addValue("identityId", identityId).addValue("language", language),
                Integer.class);
        return Objects.requireNonNull(value);
    }

    private void upsertCompetitionLocalization(UUID id, CompetitionLocalization value) {
        Objects.requireNonNull(value, "localization");
        jdbc.update(
                """
                INSERT INTO minduel.competition_localisation (
                    competition_version_id, title, description, examples, warnings
                ) VALUES (:id, :title, :description, CAST(:examples AS jsonb), CAST(:warnings AS jsonb))
                ON CONFLICT (competition_version_id) DO UPDATE SET
                    title=EXCLUDED.title, description=EXCLUDED.description,
                    examples=EXCLUDED.examples, warnings=EXCLUDED.warnings
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("title", required(value.title(), 200, "title"))
                        .addValue("description", required(value.description(), 5000, "description"))
                        .addValue("examples", json(value.examples() == null ? List.of() : value.examples()))
                        .addValue("warnings", json(value.warnings() == null ? List.of() : value.warnings())));
    }

    private void upsertQuestionLocalization(UUID id, QuestionLocalization value) {
        Objects.requireNonNull(value, "localization");
        jdbc.update(
                """
                INSERT INTO minduel.question_localisation (question_version_id, wording, explanation, tags)
                VALUES (:id, :wording, :explanation, CAST(:tags AS jsonb))
                ON CONFLICT (question_version_id) DO UPDATE SET
                    wording=EXCLUDED.wording, explanation=EXCLUDED.explanation, tags=EXCLUDED.tags
                """,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("wording", plainText(value.wording(), "wording"))
                        .addValue(
                                "explanation",
                                value.explanation() == null ? null : plainText(value.explanation(), "explanation"))
                        .addValue("tags", json(value.tags() == null ? List.of() : value.tags())));
    }

    private void upsertVector(
            String table, String idColumn, UUID id, List<Double> vector, boolean neutral, String algorithmVersion) {
        String rendered = neutral ? null : vectorLiteral(vector);
        String neutralColumns = table.equals("question_affinity_target") ? ", neutral" : "";
        String neutralValues = table.equals("question_affinity_target") ? ", :neutral" : "";
        String neutralUpdate = table.equals("question_affinity_target") ? ", neutral=EXCLUDED.neutral" : "";
        jdbc.update(
                "INSERT INTO minduel." + table + " (" + idColumn + ", values, algorithm_version" + neutralColumns
                        + ") VALUES (:id, CAST(:values AS vector), :algorithm" + neutralValues + ") ON CONFLICT ("
                        + idColumn
                        + ") DO UPDATE SET values=EXCLUDED.values, algorithm_version=EXCLUDED.algorithm_version"
                        + neutralUpdate,
                new MapSqlParameterSource()
                        .addValue("id", id)
                        .addValue("values", rendered)
                        .addValue("algorithm", required(algorithmVersion, 40, "algorithmVersion"))
                        .addValue("neutral", neutral));
    }

    private Map<String, Object> snapshot(ContentKind kind, UUID id) {
        return kind == ContentKind.COMPETITION ? competitionSnapshot(id) : questionSnapshot(id);
    }

    private void refreshHash(ContentKind kind, UUID id) {
        Map<String, Object> canonical = new LinkedHashMap<>(snapshot(kind, id));
        canonical.remove("contentHash");
        canonical.remove("lockVersion");
        int changed = jdbc.update(
                "UPDATE minduel." + kind.versionTable() + " SET content_hash=:hash WHERE id=:id AND lifecycle='DRAFT'",
                new MapSqlParameterSource().addValue("hash", hash(canonical)).addValue("id", id));
        requireChanged(changed, "draft content hash refresh was rejected");
    }

    private Map<String, Object> competitionSnapshot(UUID id) {
        try {
            Map<String, Object> row = jdbc.queryForMap("""
                    SELECT v.id, v.competition_id, c.stable_key, v.version, v.lock_version,
                           trim(v.language) AS language,
                           v.lifecycle, v.difficulty, v.duration_minutes, v.safety_class,
                           trim(v.content_hash) AS content_hash, v.author_id, v.approver_id, v.activated_at,
                           l.title, l.description, l.examples, l.warnings,
                           x.values::text AS vector, x.algorithm_version
                      FROM minduel.competition_version v
                      JOIN minduel.competition c ON c.id=v.competition_id
                 LEFT JOIN minduel.competition_localisation l ON l.competition_version_id=v.id
                 LEFT JOIN minduel.competition_vector x ON x.competition_version_id=v.id
                     WHERE v.id=:id
                    """, Map.of("id", id));
            return normalize(row);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("competition version not found");
        }
    }

    private Map<String, Object> questionSnapshot(UUID id) {
        try {
            Map<String, Object> row = jdbc.queryForMap("""
                    SELECT v.id, v.question_id, q.stable_key, v.version, v.lock_version,
                           trim(v.language) AS language,
                           v.lifecycle, v.difficulty, v.safety_class, v.scoring_guidance,
                           v.source_ref, v.licence_ref, trim(v.content_hash) AS content_hash,
                           v.author_id, v.approver_id, v.activated_at,
                           l.wording, l.explanation, l.tags,
                           x.values::text AS affinity_target, x.neutral, x.algorithm_version
                      FROM minduel.question_version v
                      JOIN minduel.question q ON q.id=v.question_id
                 LEFT JOIN minduel.question_localisation l ON l.question_version_id=v.id
                 LEFT JOIN minduel.question_affinity_target x ON x.question_version_id=v.id
                     WHERE v.id=:id
                    """, Map.of("id", id));
            return normalize(row);
        } catch (EmptyResultDataAccessException exception) {
            throw new IllegalArgumentException("question version not found");
        }
    }

    private Map<String, Object> normalize(Map<String, Object> row) {
        Map<String, Object> result = new LinkedHashMap<>();
        row.forEach((key, value) -> result.put(camel(key), normalizeValue(value)));
        return result;
    }

    private Object normalizeValue(Object value) {
        if (value != null
                && "org.postgresql.util.PGobject".equals(value.getClass().getName())) {
            try {
                return mapper.readValue(value.toString(), Object.class);
            } catch (JsonProcessingException exception) {
                throw new IllegalStateException("stored catalogue JSON is invalid", exception);
            }
        }
        return value;
    }

    private static String camel(String value) {
        StringBuilder result = new StringBuilder();
        boolean upper = false;
        for (char character : value.toCharArray()) {
            if (character == '_') {
                upper = true;
            } else {
                result.append(upper ? Character.toUpperCase(character) : character);
                upper = false;
            }
        }
        return result.toString();
    }

    private void requireAuthorDraft(Map<String, Object> snapshot, AdminOperationContext context) {
        if (!"DRAFT".equals(snapshot.get("lifecycle"))
                || !context.actor().administratorId().equals(snapshot.get("authorId"))) {
            throw new IllegalStateException("only the draft author may edit this content version");
        }
    }

    private String hash(Object value) {
        try {
            byte[] canonical = mapper.writeValueAsString(value).getBytes(StandardCharsets.UTF_8);
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical));
        } catch (JsonProcessingException | NoSuchAlgorithmException exception) {
            throw new IllegalStateException("content hash cannot be generated", exception);
        }
    }

    private String json(Object value) {
        try {
            return mapper.writeValueAsString(value);
        } catch (JsonProcessingException exception) {
            throw new IllegalArgumentException("content metadata is not serializable", exception);
        }
    }

    private static String vectorLiteral(List<Double> values) {
        return "[" + String.join(",", values.stream().map(String::valueOf).toList()) + "]";
    }

    private static void validateVector(List<Double> values, boolean neutral) {
        if (neutral) {
            if (values != null && !values.isEmpty()) throw new IllegalArgumentException("neutral target has no vector");
            return;
        }
        if (values == null
                || values.size() != DIMENSIONS
                || values.stream()
                        .anyMatch(value -> value == null || !Double.isFinite(value) || value < -1 || value > 1)) {
            throw new IllegalArgumentException("vector must contain 32 finite values in [-1, 1]");
        }
    }

    private static void validateLanguage(String language) {
        if (!List.of("en", "ar").contains(language)) throw new IllegalArgumentException("language must be en or ar");
    }

    private static String required(String value, int maximum, String name) {
        String normalized = Objects.requireNonNull(value, name).strip();
        if (normalized.isEmpty() || normalized.length() > maximum) {
            throw new IllegalArgumentException(name + " has an invalid length");
        }
        return normalized;
    }

    private static String plainText(String value, String name) {
        String normalized = required(value, 5000, name);
        if (normalized.matches("(?s).*<[^>]+>.*")) throw new IllegalArgumentException(name + " must be plain text");
        return normalized;
    }

    private static int positive(int value, String name) {
        if (value < 1) throw new IllegalArgumentException(name + " must be positive");
        return value;
    }

    private static void requireChanged(int changed, String message) {
        if (changed != 1) throw new IllegalStateException(message);
    }

    public enum ContentKind {
        COMPETITION("competition_version", "COMPETITION_VERSION"),
        QUESTION("question_version", "QUESTION_VERSION");

        private final String versionTable;
        private final String objectType;

        ContentKind(String versionTable, String objectType) {
            this.versionTable = versionTable;
            this.objectType = objectType;
        }

        String versionTable() {
            return versionTable;
        }

        String objectType() {
            return objectType;
        }
    }

    public record CompetitionLocalization(
            String title, String description, List<String> examples, List<String> warnings) {}

    public record QuestionLocalization(String wording, String explanation, List<String> tags) {}

    public record CompetitionDraft(
            String stableKey,
            String language,
            String difficulty,
            int durationMinutes,
            String safetyClass,
            CompetitionLocalization localization,
            List<Double> vector,
            String algorithmVersion) {}

    public record QuestionDraft(
            String stableKey,
            String language,
            String difficulty,
            String safetyClass,
            String scoringGuidance,
            String sourceRef,
            String licenceRef,
            QuestionLocalization localization,
            List<Double> affinityTarget,
            boolean neutralTarget,
            String algorithmVersion) {}
}
