package com.minduel.common.redis;

import java.time.Duration;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Canonical Redis key factories and policy metadata for Minduel ephemeral coordination.
 *
 * <p>Keys must never embed private raw values (email, tokens, vectors, aliases). Account identity
 * appears only as a canonical UUID where membership is required.
 */
public final class RedisKeys {
    private static final Pattern SEGMENT = Pattern.compile("^[A-Za-z0-9._-]{1,64}$");
    /** Opaque actor digest for rate keys (hex only; never raw email/token/identifiers). */
    private static final Pattern ACTOR_HASH = Pattern.compile("^[a-f0-9]{16,64}$");
    private static final Set<String> LANGUAGES = Set.of("en", "ar");
    private static final Set<String> MODES = Set.of("random", "competition");
    private static final Set<String> PROTOCOL_TIERS = Set.of("v1", "webrtc-v1");

    /** Sorted-set queue membership; score is join epoch millis; TTL refreshed by heartbeat. */
    public static final KeyDefinition QUEUE = new KeyDefinition(
            "queue:{language}:{mode}:{competitionOrRandom}:{protocolTier}",
            RedisType.SORTED_SET,
            "member=accountId (canonical UUID); score=joinedAtEpochMillis",
            "TTL refreshed by heartbeat (no fixed idle expiry while heartbeats continue)");

    /** Hash of a participant's current queue membership; expires unless heartbeated. */
    public static final KeyDefinition QUEUE_MEMBER = new KeyDefinition(
            "queue-member:{accountId}",
            RedisType.HASH,
            "fields=partition,membershipId,joinedAt,heartbeatAt",
            "TTL 45 seconds (renewed by heartbeat)");

    /** Hash of current app/queue/battle presence; short TTL renewed by heartbeat. */
    public static final KeyDefinition PRESENCE = new KeyDefinition(
            "presence:{accountId}",
            RedisType.HASH,
            "fields=sessionId,websocketConnectionId,status,lastSeenAt",
            "TTL 45 seconds (renewed by heartbeat)");

    /**
     * Hash of a two-user match acceptance lease keyed by match id.
     *
     * <p>KB §23.4 reservation family; acceptance window is 20s with a small cleanup margin → 30s
     * fixed TTL.
     */
    public static final KeyDefinition RESERVATION = new KeyDefinition(
            "reservation:{matchId}",
            RedisType.HASH,
            "fields=accounts,leaseVersion,expiry,decisions",
            "TTL 30 seconds");

    /**
     * String encoding the single live context for an account (at most one of queue, reservation, or
     * battle). Value format {@code QUEUE|RESERVATION|BATTLE} plus the related id; TTL refreshed and
     * transactionally coordinated with queue/reservation/battle transitions (BR-001).
     */
    public static final KeyDefinition ACCOUNT_LIVE_CONTEXT = new KeyDefinition(
            "account-live-context:{accountId}",
            RedisType.STRING,
            "value=QUEUE|RESERVATION|BATTLE plus id (canonical UUID)",
            "TTL refreshed and transactionally coordinated; bounded by active live-context lifetime"
                    + " (cleared on transition end; never unbounded retention)");

    /**
     * Redis Stream of bounded, recipient-neutral battle event references for client replay after
     * reconnect. Not the durable system of record (PostgreSQL event history remains authoritative).
     */
    public static final KeyDefinition BATTLE_REPLAY = new KeyDefinition(
            "battle-replay:{battleId}",
            RedisType.STREAM,
            "bounded recipient-neutral event references",
            "TTL 15 minutes after battle completion");

    /**
     * Per-participant last acknowledged battle event sequence for replay/resume. Value is a
     * monotonic sequence number only (no private payload).
     */
    public static final KeyDefinition BATTLE_ACK = new KeyDefinition(
            "battle-ack:{battleId}:{accountId}",
            RedisType.STRING,
            "last acknowledged sequence",
            "TTL battle duration plus 15 minutes");

    /**
     * Distributed rate-limit counter / sliding window (KB §23.4 ratelimit family). Actor identity
     * appears only as an opaque hash — never raw email, token or private identifier.
     */
    public static final KeyDefinition RATE = new KeyDefinition(
            "rate:{scope}:{actorHash}:{action}",
            RedisType.COUNTER_SLIDING_WINDOW,
            "counter/sliding window; actorHash opaque digest only — no raw email/token/private identifier",
            "bounded window-specific TTL (never unbounded retention)");

    /**
     * Idempotent command/result cache (KB §23.4 idempotency family). Payload bodies stay out of the
     * key; the hash stores request digest and response reference only.
     */
    public static final KeyDefinition IDEMPOTENCY = new KeyDefinition(
            "idempotency:{accountId}:{operation}:{key}",
            RedisType.HASH,
            "fields=requestHash,responseCode,responsePayloadReference",
            "TTL 24 hours");

    /**
     * Single-use LiveKit/media grant nonce for one participant in a battle. Value is an opaque nonce
     * only; never stores media credentials or private identity material in the key.
     */
    public static final KeyDefinition MEDIA_GRANT = new KeyDefinition(
            "media-grant:{battleId}:{accountId}",
            RedisType.STRING,
            "single-use grant nonce",
            "TTL 2 minutes");

    /**
     * Short-lived cache of emergency kill-switch / feature states. PostgreSQL remains the durable
     * source of truth; Redis holds a versioned snapshot only (D-031).
     */
    public static final KeyDefinition KILL_SWITCHES = new KeyDefinition(
            "kill-switches",
            RedisType.HASH,
            "versioned feature states cached from PostgreSQL",
            "TTL 30 seconds");

    /**
     * Active catalogue content version pointer for one language partition (EN/AR isolation).
     * Value is the active catalogue version id (canonical UUID); PostgreSQL remains durable truth.
     */
    public static final KeyDefinition CATALOGUE_VERSION = new KeyDefinition(
            "catalogue-version:{language}",
            RedisType.STRING,
            "active catalogue version",
            "TTL 5 minutes");

    public static final Duration QUEUE_MEMBER_TTL = Duration.ofSeconds(45);
    public static final Duration PRESENCE_TTL = Duration.ofSeconds(45);
    public static final Duration RESERVATION_TTL = Duration.ofSeconds(30);
    /** Post-completion retention bound for {@link #BATTLE_REPLAY}. */
    public static final Duration BATTLE_REPLAY_TTL = Duration.ofMinutes(15);
    /**
     * Post-completion retention margin for {@link #BATTLE_ACK}; total TTL is battle duration plus
     * this margin.
     */
    public static final Duration BATTLE_ACK_POST_COMPLETION_TTL = Duration.ofMinutes(15);
    /** Upper bound for a single rate-limit window TTL. */
    public static final Duration RATE_MAX_WINDOW_TTL = Duration.ofHours(1);
    public static final Duration IDEMPOTENCY_TTL = Duration.ofHours(24);
    public static final Duration MEDIA_GRANT_TTL = Duration.ofMinutes(2);
    public static final Duration KILL_SWITCHES_TTL = Duration.ofSeconds(30);
    public static final Duration CATALOGUE_VERSION_TTL = Duration.ofMinutes(5);

    public static final String QUEUE_MEMBER_FIELD_PARTITION = "partition";
    public static final String QUEUE_MEMBER_FIELD_MEMBERSHIP_ID = "membershipId";
    public static final String QUEUE_MEMBER_FIELD_JOINED_AT = "joinedAt";
    public static final String QUEUE_MEMBER_FIELD_HEARTBEAT_AT = "heartbeatAt";

    public static final String PRESENCE_FIELD_SESSION_ID = "sessionId";
    public static final String PRESENCE_FIELD_WEBSOCKET_CONNECTION_ID = "websocketConnectionId";
    public static final String PRESENCE_FIELD_STATUS = "status";
    public static final String PRESENCE_FIELD_LAST_SEEN_AT = "lastSeenAt";

    public static final String RESERVATION_FIELD_ACCOUNTS = "accounts";
    public static final String RESERVATION_FIELD_LEASE_VERSION = "leaseVersion";
    public static final String RESERVATION_FIELD_EXPIRY = "expiry";
    public static final String RESERVATION_FIELD_DECISIONS = "decisions";

    public static final String LIVE_CONTEXT_KIND_QUEUE = "QUEUE";
    public static final String LIVE_CONTEXT_KIND_RESERVATION = "RESERVATION";
    public static final String LIVE_CONTEXT_KIND_BATTLE = "BATTLE";

    public static final String IDEMPOTENCY_FIELD_REQUEST_HASH = "requestHash";
    public static final String IDEMPOTENCY_FIELD_RESPONSE_CODE = "responseCode";
    public static final String IDEMPOTENCY_FIELD_RESPONSE_PAYLOAD_REFERENCE = "responsePayloadReference";

    public static final String KILL_SWITCHES_FIELD_VERSION = "version";
    public static final String KILL_SWITCHES_FIELD_STATES = "states";

    private RedisKeys() {}

    /**
     * Builds {@code queue:{language}:{mode}:{competitionOrRandom}:{protocolTier}}.
     *
     * @param language ISO language partition ({@code en} or {@code ar})
     * @param mode {@code random} or {@code competition}
     * @param competitionOrRandom competition version id (canonical UUID) or the token {@code random}
     * @param protocolTier client media/control protocol tier (e.g. {@code v1})
     */
    public static String queue(
            String language, String mode, String competitionOrRandom, String protocolTier) {
        String lang = requireLanguage(language);
        String normalizedMode = requireMode(mode);
        String competition = requireCompetitionOrRandom(competitionOrRandom);
        String tier = requireProtocolTier(protocolTier);
        return "queue:" + lang + ":" + normalizedMode + ":" + competition + ":" + tier;
    }

    /**
     * Builds {@code queue-member:{accountId}} for the membership hash of one account.
     *
     * @param accountId participant account id (canonical UUID string form)
     */
    public static String queueMember(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return "queue-member:" + accountId;
    }

    /**
     * Builds {@code presence:{accountId}} for the short-lived presence hash of one account.
     *
     * @param accountId participant account id (canonical UUID string form)
     */
    public static String presence(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return "presence:" + accountId;
    }

    /**
     * Builds {@code reservation:{matchId}} for the two-user acceptance lease hash.
     *
     * @param matchId match / reservation id (canonical UUID string form)
     */
    public static String reservation(UUID matchId) {
        Objects.requireNonNull(matchId, "matchId");
        return "reservation:" + matchId;
    }

    /**
     * Builds {@code account-live-context:{accountId}} for the single live context string of one
     * account.
     *
     * @param accountId participant account id (canonical UUID string form)
     */
    public static String accountLiveContext(UUID accountId) {
        Objects.requireNonNull(accountId, "accountId");
        return "account-live-context:" + accountId;
    }

    /**
     * Formats the live-context string value {@code KIND:id} where KIND is QUEUE, RESERVATION or
     * BATTLE and id is a canonical UUID.
     */
    public static String liveContextValue(String kind, UUID relatedId) {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(relatedId, "relatedId");
        String normalized = kind.trim().toUpperCase(Locale.ROOT);
        if (!LIVE_CONTEXT_KIND_QUEUE.equals(normalized)
                && !LIVE_CONTEXT_KIND_RESERVATION.equals(normalized)
                && !LIVE_CONTEXT_KIND_BATTLE.equals(normalized)) {
            throw new IllegalArgumentException("kind must be QUEUE, RESERVATION or BATTLE");
        }
        return normalized + ":" + relatedId;
    }

    public static Duration queueMemberTtl() {
        return QUEUE_MEMBER_TTL;
    }

    public static Duration presenceTtl() {
        return PRESENCE_TTL;
    }

    public static Duration reservationTtl() {
        return RESERVATION_TTL;
    }

    /**
     * Builds {@code battle-replay:{battleId}} for the recipient-neutral battle event replay stream.
     *
     * @param battleId battle id (canonical UUID string form)
     */
    public static String battleReplay(UUID battleId) {
        Objects.requireNonNull(battleId, "battleId");
        return "battle-replay:" + battleId;
    }

    public static Duration battleReplayTtl() {
        return BATTLE_REPLAY_TTL;
    }

    /**
     * Builds {@code battle-ack:{battleId}:{accountId}} for the last acknowledged sequence string.
     *
     * @param battleId battle id (canonical UUID string form)
     * @param accountId participant account id (canonical UUID string form)
     */
    public static String battleAck(UUID battleId, UUID accountId) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        return "battle-ack:" + battleId + ":" + accountId;
    }

    /**
     * Total TTL for a battle-ack key: {@code battleDuration + 15 minutes}.
     *
     * @param battleDuration measured or planned active battle lifetime (non-negative)
     */
    public static Duration battleAckTtl(Duration battleDuration) {
        Objects.requireNonNull(battleDuration, "battleDuration");
        if (battleDuration.isNegative()) {
            throw new IllegalArgumentException("battleDuration must be non-negative");
        }
        return battleDuration.plus(BATTLE_ACK_POST_COMPLETION_TTL);
    }

    /** Post-completion margin included in {@link #battleAckTtl(Duration)}. */
    public static Duration battleAckPostCompletionTtl() {
        return BATTLE_ACK_POST_COMPLETION_TTL;
    }

    /**
     * Builds {@code rate:{scope}:{actorHash}:{action}} for a rate-limit counter / sliding window.
     *
     * @param scope rate scope (may encode language partition, e.g. {@code api-en})
     * @param actorHash opaque lowercase hex digest of the actor (16–64 hex chars)
     * @param action action name within the scope
     */
    public static String rate(String scope, String actorHash, String action) {
        String normalizedScope = requireSegment(scope, "scope").toLowerCase(Locale.ROOT);
        String hash = requireActorHash(actorHash);
        String normalizedAction = requireSegment(action, "action").toLowerCase(Locale.ROOT);
        return "rate:" + normalizedScope + ":" + hash + ":" + normalizedAction;
    }

    /**
     * Validates and returns a window-specific rate TTL that is positive and at most
     * {@link #RATE_MAX_WINDOW_TTL}.
     */
    public static Duration rateTtl(Duration window) {
        Objects.requireNonNull(window, "window");
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("window must be positive");
        }
        if (window.compareTo(RATE_MAX_WINDOW_TTL) > 0) {
            throw new IllegalArgumentException("window exceeds RATE_MAX_WINDOW_TTL");
        }
        return window;
    }

    public static Duration rateMaxWindowTtl() {
        return RATE_MAX_WINDOW_TTL;
    }

    /**
     * Builds {@code idempotency:{accountId}:{operation}:{key}} for the idempotent result hash.
     *
     * @param accountId principal account id (canonical UUID)
     * @param operation operation name segment
     * @param key client or server idempotency key segment (not a private raw credential)
     */
    public static String idempotency(UUID accountId, String operation, String key) {
        Objects.requireNonNull(accountId, "accountId");
        String op = requireSegment(operation, "operation").toLowerCase(Locale.ROOT);
        String idemKey = requireSegment(key, "key");
        return "idempotency:" + accountId + ":" + op + ":" + idemKey;
    }

    public static Duration idempotencyTtl() {
        return IDEMPOTENCY_TTL;
    }

    /**
     * Builds {@code media-grant:{battleId}:{accountId}} for a single-use media grant nonce.
     *
     * @param battleId battle id (canonical UUID string form)
     * @param accountId participant account id (canonical UUID string form)
     */
    public static String mediaGrant(UUID battleId, UUID accountId) {
        Objects.requireNonNull(battleId, "battleId");
        Objects.requireNonNull(accountId, "accountId");
        return "media-grant:" + battleId + ":" + accountId;
    }

    public static Duration mediaGrantTtl() {
        return MEDIA_GRANT_TTL;
    }

    /**
     * Returns the fixed global key {@code kill-switches} for the versioned feature-state cache.
     *
     * <p>This key has no account or private identifier segments.
     */
    public static String killSwitches() {
        return "kill-switches";
    }

    public static Duration killSwitchesTtl() {
        return KILL_SWITCHES_TTL;
    }

    /**
     * Builds {@code catalogue-version:{language}} for the active catalogue version pointer.
     *
     * @param language ISO language partition ({@code en} or {@code ar})
     */
    public static String catalogueVersion(String language) {
        return "catalogue-version:" + requireLanguage(language);
    }

    public static Duration catalogueVersionTtl() {
        return CATALOGUE_VERSION_TTL;
    }

    public enum RedisType {
        SORTED_SET,
        HASH,
        STRING,
        SET,
        STREAM,
        /** Counter or sliding-window structure used by rate limits. */
        COUNTER_SLIDING_WINDOW
    }

    public record KeyDefinition(String pattern, RedisType type, String contentRule, String ttlRule) {
        public KeyDefinition {
            Objects.requireNonNull(pattern, "pattern");
            Objects.requireNonNull(type, "type");
            Objects.requireNonNull(contentRule, "contentRule");
            Objects.requireNonNull(ttlRule, "ttlRule");
        }
    }

    private static String requireLanguage(String language) {
        String value = requireSegment(language, "language").toLowerCase(Locale.ROOT);
        if (!LANGUAGES.contains(value)) {
            throw new IllegalArgumentException("language must be en or ar");
        }
        return value;
    }

    private static String requireMode(String mode) {
        String value = requireSegment(mode, "mode").toLowerCase(Locale.ROOT);
        if (!MODES.contains(value)) {
            throw new IllegalArgumentException("mode must be random or competition");
        }
        return value;
    }

    private static String requireCompetitionOrRandom(String competitionOrRandom) {
        String value = requireSegment(competitionOrRandom, "competitionOrRandom");
        if ("random".equalsIgnoreCase(value)) {
            return "random";
        }
        return requireCanonicalUuid(value, "competitionOrRandom").toString();
    }

    private static String requireProtocolTier(String protocolTier) {
        String value = requireSegment(protocolTier, "protocolTier").toLowerCase(Locale.ROOT);
        if (!PROTOCOL_TIERS.contains(value)) {
            throw new IllegalArgumentException("unsupported protocolTier");
        }
        return value;
    }

    private static UUID requireCanonicalUuid(String value, String name) {
        UUID parsed;
        try {
            parsed = UUID.fromString(value);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(name + " must be a canonical UUID or 'random'", ex);
        }
        if (!parsed.toString().equals(value)) {
            throw new IllegalArgumentException(name + " must use canonical UUID string form");
        }
        return parsed;
    }

    private static String requireSegment(String value, String name) {
        Objects.requireNonNull(value, name);
        String trimmed = value.trim();
        if (!SEGMENT.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(name + " contains unsupported characters");
        }
        if (containsPrivateRawHint(trimmed)) {
            throw new IllegalArgumentException(name + " must not embed private raw values");
        }
        return trimmed;
    }

    private static String requireActorHash(String actorHash) {
        Objects.requireNonNull(actorHash, "actorHash");
        String trimmed = actorHash.trim().toLowerCase(Locale.ROOT);
        if (!ACTOR_HASH.matcher(trimmed).matches()) {
            throw new IllegalArgumentException(
                    "actorHash must be a lowercase hex digest of length 16–64");
        }
        if (containsPrivateRawHint(trimmed)) {
            throw new IllegalArgumentException("actorHash must not embed private raw values");
        }
        return trimmed;
    }

    private static boolean containsPrivateRawHint(String value) {
        String lower = value.toLowerCase(Locale.ROOT);
        return lower.contains("@")
                || lower.contains("token")
                || lower.contains("email")
                || lower.contains("password")
                || lower.contains("vector");
    }
}
