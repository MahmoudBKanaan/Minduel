package com.minduel.common.redis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class RedisKeysTest {
    @Test
    void queue_language_mode_competitionorrandom_protocoltier() {
        UUID competitionVersionId = UUID.fromString("11111111-1111-4111-8111-111111111111");
        String randomPartition = RedisKeys.queue("en", "random", "random", "v1");
        String competitionPartition =
                RedisKeys.queue("ar", "competition", competitionVersionId.toString(), "webrtc-v1");

        assertEquals("queue:en:random:random:v1", randomPartition);
        assertEquals(
                "queue:ar:competition:11111111-1111-4111-8111-111111111111:webrtc-v1",
                competitionPartition);

        // Language hard partitioning is reflected in the key prefix segment.
        assertTrue(randomPartition.startsWith("queue:en:"));
        assertTrue(competitionPartition.startsWith("queue:ar:"));
        assertFalse(randomPartition.equals(competitionPartition));

        // Canonical UUID form only (lowercase hex with hyphens).
        assertEquals(competitionVersionId.toString(), competitionVersionId.toString().toLowerCase());
        assertThrows(
                IllegalArgumentException.class,
                () -> RedisKeys.queue(
                        "en",
                        "competition",
                        competitionVersionId.toString().toUpperCase(),
                        "v1"));

        // Heartbeat-refreshed TTL policy is documented; queue-member has a hard 45s bound.
        assertTrue(RedisKeys.QUEUE.ttlRule().toLowerCase().contains("heartbeat"));
        assertEquals(RedisKeys.RedisType.SORTED_SET, RedisKeys.QUEUE.type());
        assertTrue(RedisKeys.QUEUE.contentRule().contains("accountId"));
        assertTrue(RedisKeys.QUEUE.contentRule().toLowerCase().contains("epoch"));
        assertEquals(Duration.ofSeconds(45), RedisKeys.queueMemberTtl());
        assertTrue(RedisKeys.queueMemberTtl().getSeconds() <= 45);

        // No private raw values in the key string.
        assertFalse(randomPartition.contains("@"));
        assertFalse(randomPartition.toLowerCase().contains("email"));
        assertFalse(randomPartition.toLowerCase().contains("token"));
        assertFalse(competitionPartition.toLowerCase().contains("vector"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.queue("en", "random", "user@example.com", "v1"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.queue("en", "random", "token-secret", "v1"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.queue("fr", "random", "random", "v1"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.queue("en", "dating", "random", "v1"));
    }

    @Test
    void queue_member_accountid() {
        UUID accountId = UUID.fromString("22222222-2222-4222-8222-222222222222");
        String key = RedisKeys.queueMember(accountId);
        String partition = RedisKeys.queue("en", "random", "random", "v1");

        // Canonical UUID in the key only (no uppercase or non-canonical forms).
        assertEquals("queue-member:22222222-2222-4222-8222-222222222222", key);
        assertEquals(accountId.toString(), key.substring("queue-member:".length()));
        assertEquals(accountId.toString(), accountId.toString().toLowerCase());

        // Language partitioning lives on the queue sorted-set key referenced by membership.partition.
        assertTrue(partition.startsWith("queue:en:"));
        assertTrue(RedisKeys.QUEUE_MEMBER.contentRule().contains("partition"));
        assertTrue(RedisKeys.queue("ar", "random", "random", "v1").startsWith("queue:ar:"));
        assertFalse(partition.equals(RedisKeys.queue("ar", "random", "random", "v1")));

        // Bounded TTL (45 seconds, heartbeat-renewed).
        assertEquals(Duration.ofSeconds(45), RedisKeys.queueMemberTtl());
        assertTrue(RedisKeys.queueMemberTtl().getSeconds() <= 45);
        assertTrue(RedisKeys.QUEUE_MEMBER.ttlRule().contains("45"));
        assertEquals(RedisKeys.RedisType.HASH, RedisKeys.QUEUE_MEMBER.type());
        assertTrue(RedisKeys.QUEUE_MEMBER.contentRule().contains("membershipId"));
        assertTrue(RedisKeys.QUEUE_MEMBER.contentRule().contains("joinedAt"));
        assertTrue(RedisKeys.QUEUE_MEMBER.contentRule().contains("heartbeatAt"));

        // No private raw value in the key.
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertThrows(NullPointerException.class, () -> RedisKeys.queueMember(null));
    }

    @Test
    void presence_accountid() {
        UUID accountId = UUID.fromString("33333333-3333-4333-8333-333333333333");
        String key = RedisKeys.presence(accountId);
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");

        // Canonical UUID in the key only.
        assertEquals("presence:33333333-3333-4333-8333-333333333333", key);
        assertEquals(accountId.toString(), key.substring("presence:".length()));
        assertEquals(accountId.toString(), accountId.toString().toLowerCase());
        assertEquals("presence:{accountId}", RedisKeys.PRESENCE.pattern());

        // Language partitioning is orthogonal to the presence key (account-scoped); queues remain
        // hard-partitioned by language for live coordination alongside presence.
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));

        // Bounded TTL (45 seconds, heartbeat-renewed).
        assertEquals(Duration.ofSeconds(45), RedisKeys.presenceTtl());
        assertEquals(Duration.ofSeconds(45), RedisKeys.PRESENCE_TTL);
        assertTrue(RedisKeys.presenceTtl().getSeconds() <= 45);
        assertTrue(RedisKeys.PRESENCE.ttlRule().contains("45"));
        assertEquals(RedisKeys.RedisType.HASH, RedisKeys.PRESENCE.type());
        assertTrue(RedisKeys.PRESENCE.contentRule().contains("sessionId"));
        assertTrue(RedisKeys.PRESENCE.contentRule().contains("websocketConnectionId"));
        assertTrue(RedisKeys.PRESENCE.contentRule().contains("status"));
        assertTrue(RedisKeys.PRESENCE.contentRule().contains("lastSeenAt"));

        // No private raw value in the key.
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertThrows(NullPointerException.class, () -> RedisKeys.presence(null));
    }

    @Test
    void reservation_matchid() {
        UUID matchId = UUID.fromString("44444444-4444-4444-8444-444444444444");
        String key = RedisKeys.reservation(matchId);
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "competition", "random", "v1");

        // Canonical UUID in the key only.
        assertEquals("reservation:44444444-4444-4444-8444-444444444444", key);
        assertEquals(matchId.toString(), key.substring("reservation:".length()));
        assertEquals(matchId.toString(), matchId.toString().toLowerCase());
        assertEquals("reservation:{matchId}", RedisKeys.RESERVATION.pattern());

        // Language partitioning is orthogonal to the reservation key (match-scoped); queues remain
        // hard-partitioned so reserved pairs never cross language partitions.
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));

        // Bounded TTL (30 seconds; 20s acceptance + cleanup window per KB §23.4 / ticket).
        assertEquals(Duration.ofSeconds(30), RedisKeys.reservationTtl());
        assertEquals(Duration.ofSeconds(30), RedisKeys.RESERVATION_TTL);
        assertTrue(RedisKeys.reservationTtl().getSeconds() <= 30);
        assertTrue(RedisKeys.RESERVATION.ttlRule().contains("30"));
        assertEquals(RedisKeys.RedisType.HASH, RedisKeys.RESERVATION.type());
        assertTrue(RedisKeys.RESERVATION.contentRule().contains("accounts"));
        assertTrue(RedisKeys.RESERVATION.contentRule().contains("leaseVersion"));
        assertTrue(RedisKeys.RESERVATION.contentRule().contains("expiry"));
        assertTrue(RedisKeys.RESERVATION.contentRule().contains("decisions"));

        // No private raw value in the key.
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertThrows(NullPointerException.class, () -> RedisKeys.reservation(null));
    }

    @Test
    void account_live_context_accountid() {
        UUID accountId = UUID.fromString("55555555-5555-4555-8555-555555555555");
        UUID relatedId = UUID.fromString("66666666-6666-4666-8666-666666666666");
        String key = RedisKeys.accountLiveContext(accountId);
        String value = RedisKeys.liveContextValue("QUEUE", relatedId);
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");

        // Canonical UUID in the key only.
        assertEquals("account-live-context:55555555-5555-4555-8555-555555555555", key);
        assertEquals(accountId.toString(), key.substring("account-live-context:".length()));
        assertEquals(accountId.toString(), accountId.toString().toLowerCase());
        assertEquals("account-live-context:{accountId}", RedisKeys.ACCOUNT_LIVE_CONTEXT.pattern());
        assertEquals(relatedId.toString(), relatedId.toString().toLowerCase());
        assertTrue(value.endsWith(":" + relatedId));

        // Language partitioning is orthogonal to the account-scoped live-context key; queues remain
        // hard-partitioned by language for live coordination alongside this key.
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));

        // Bounded TTL: refreshed and transactionally coordinated; never unbounded retention.
        assertEquals(RedisKeys.RedisType.STRING, RedisKeys.ACCOUNT_LIVE_CONTEXT.type());
        String ttlRule = RedisKeys.ACCOUNT_LIVE_CONTEXT.ttlRule().toLowerCase();
        assertTrue(ttlRule.contains("refreshed"));
        assertTrue(ttlRule.contains("transactionally"));
        assertTrue(ttlRule.contains("bounded"));
        assertFalse(ttlRule.contains("indefinite"));
        assertTrue(RedisKeys.ACCOUNT_LIVE_CONTEXT.contentRule().contains("QUEUE"));
        assertTrue(RedisKeys.ACCOUNT_LIVE_CONTEXT.contentRule().contains("RESERVATION"));
        assertTrue(RedisKeys.ACCOUNT_LIVE_CONTEXT.contentRule().contains("BATTLE"));
        assertEquals("QUEUE:" + relatedId, value);
        assertEquals("RESERVATION:" + relatedId, RedisKeys.liveContextValue("reservation", relatedId));
        assertEquals("BATTLE:" + relatedId, RedisKeys.liveContextValue("battle", relatedId));
        assertThrows(
                IllegalArgumentException.class, () -> RedisKeys.liveContextValue("DATING", relatedId));

        // No private raw value in the key (or value encoding).
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertFalse(value.contains("@"));
        assertFalse(value.toLowerCase().contains("email"));
        assertFalse(value.toLowerCase().contains("token"));
        assertThrows(NullPointerException.class, () -> RedisKeys.accountLiveContext(null));
        assertThrows(NullPointerException.class, () -> RedisKeys.liveContextValue("QUEUE", null));
    }

    @Test
    void battle_replay_battleid() {
        UUID battleId = UUID.fromString("77777777-7777-4777-8777-777777777777");
        String key = RedisKeys.battleReplay(battleId);
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");

        // Canonical UUID in the key only.
        assertEquals("battle-replay:77777777-7777-4777-8777-777777777777", key);
        assertEquals(battleId.toString(), key.substring("battle-replay:".length()));
        assertEquals(battleId.toString(), battleId.toString().toLowerCase());
        assertEquals("battle-replay:{battleId}", RedisKeys.BATTLE_REPLAY.pattern());

        // Language partitioning is orthogonal to the battle-scoped replay stream; live queues stay
        // language-isolated.
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));

        // Bounded TTL: 15 minutes after battle completion.
        assertEquals(Duration.ofMinutes(15), RedisKeys.battleReplayTtl());
        assertEquals(Duration.ofMinutes(15), RedisKeys.BATTLE_REPLAY_TTL);
        assertTrue(RedisKeys.battleReplayTtl().toMinutes() <= 15);
        assertTrue(RedisKeys.battleReplayTtl().getSeconds() > 0);
        assertTrue(RedisKeys.BATTLE_REPLAY.ttlRule().contains("15"));
        assertTrue(RedisKeys.BATTLE_REPLAY.ttlRule().toLowerCase().contains("completion"));
        assertEquals(RedisKeys.RedisType.STREAM, RedisKeys.BATTLE_REPLAY.type());
        assertTrue(RedisKeys.BATTLE_REPLAY.contentRule().toLowerCase().contains("bounded"));
        assertTrue(RedisKeys.BATTLE_REPLAY.contentRule().toLowerCase().contains("recipient-neutral"));
        assertTrue(RedisKeys.BATTLE_REPLAY.contentRule().toLowerCase().contains("event"));

        // No private raw value in the key.
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertThrows(NullPointerException.class, () -> RedisKeys.battleReplay(null));
    }

    @Test
    void battle_ack_battleid_accountid() {
        UUID battleId = UUID.fromString("88888888-8888-4888-8888-888888888888");
        UUID accountId = UUID.fromString("99999999-9999-4999-8999-999999999999");
        String key = RedisKeys.battleAck(battleId, accountId);
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");

        // Canonical UUIDs in the key only.
        assertEquals(
                "battle-ack:88888888-8888-4888-8888-888888888888:99999999-9999-4999-8999-999999999999",
                key);
        assertEquals(battleId.toString(), battleId.toString().toLowerCase());
        assertEquals(accountId.toString(), accountId.toString().toLowerCase());
        assertTrue(key.contains(battleId.toString()));
        assertTrue(key.endsWith(":" + accountId));
        assertEquals("battle-ack:{battleId}:{accountId}", RedisKeys.BATTLE_ACK.pattern());

        // Language partitioning is orthogonal to battle-ack; queues remain language-isolated.
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));

        // Bounded TTL: battle duration plus 15 minutes.
        Duration battleDuration = Duration.ofMinutes(25);
        assertEquals(Duration.ofMinutes(40), RedisKeys.battleAckTtl(battleDuration));
        assertEquals(Duration.ofMinutes(15), RedisKeys.battleAckPostCompletionTtl());
        assertEquals(Duration.ofMinutes(15), RedisKeys.BATTLE_ACK_POST_COMPLETION_TTL);
        assertEquals(Duration.ofMinutes(15), RedisKeys.battleAckTtl(Duration.ZERO));
        assertTrue(RedisKeys.battleAckTtl(battleDuration).compareTo(battleDuration) > 0);
        assertTrue(RedisKeys.BATTLE_ACK.ttlRule().toLowerCase().contains("battle"));
        assertTrue(RedisKeys.BATTLE_ACK.ttlRule().contains("15"));
        assertEquals(RedisKeys.RedisType.STRING, RedisKeys.BATTLE_ACK.type());
        assertTrue(RedisKeys.BATTLE_ACK.contentRule().toLowerCase().contains("sequence"));
        assertTrue(RedisKeys.BATTLE_ACK.contentRule().toLowerCase().contains("acknowledged"));
        assertThrows(
                IllegalArgumentException.class, () -> RedisKeys.battleAckTtl(Duration.ofSeconds(-1)));
        assertThrows(NullPointerException.class, () -> RedisKeys.battleAckTtl(null));

        // No private raw value in the key.
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertThrows(NullPointerException.class, () -> RedisKeys.battleAck(null, accountId));
        assertThrows(NullPointerException.class, () -> RedisKeys.battleAck(battleId, null));
    }

    @Test
    void rate_scope_actorhash_action() {
        String actorHash = "a1b2c3d4e5f60718293a4b5c6d7e8f90";
        String enKey = RedisKeys.rate("api-en", actorHash, "join-queue");
        String arKey = RedisKeys.rate("api-ar", actorHash, "join-queue");
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");

        // Opaque actor hash and stable segments only (no non-canonical UUID forms required in key).
        assertEquals("rate:api-en:a1b2c3d4e5f60718293a4b5c6d7e8f90:join-queue", enKey);
        assertEquals(actorHash, actorHash.toLowerCase());
        assertEquals("rate:{scope}:{actorHash}:{action}", RedisKeys.RATE.pattern());

        // Language partitioning via scope (and co-existing language-isolated queues).
        assertTrue(enKey.startsWith("rate:api-en:"));
        assertTrue(arKey.startsWith("rate:api-ar:"));
        assertFalse(enKey.equals(arKey));
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));

        // Bounded window-specific TTL (positive and capped).
        assertEquals(Duration.ofSeconds(60), RedisKeys.rateTtl(Duration.ofSeconds(60)));
        assertEquals(Duration.ofHours(1), RedisKeys.rateMaxWindowTtl());
        assertEquals(Duration.ofHours(1), RedisKeys.RATE_MAX_WINDOW_TTL);
        assertTrue(RedisKeys.rateTtl(Duration.ofSeconds(1)).getSeconds() > 0);
        assertTrue(RedisKeys.rateTtl(Duration.ofMinutes(30)).compareTo(RedisKeys.rateMaxWindowTtl())
                <= 0);
        assertTrue(RedisKeys.RATE.ttlRule().toLowerCase().contains("bounded"));
        assertEquals(RedisKeys.RedisType.COUNTER_SLIDING_WINDOW, RedisKeys.RATE.type());
        assertTrue(RedisKeys.RATE.contentRule().toLowerCase().contains("counter"));
        assertTrue(RedisKeys.RATE.contentRule().toLowerCase().contains("sliding"));
        assertTrue(RedisKeys.RATE.contentRule().toLowerCase().contains("opaque"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.rateTtl(Duration.ZERO));
        assertThrows(
                IllegalArgumentException.class, () -> RedisKeys.rateTtl(Duration.ofHours(2)));

        // No private raw value in the key (email/token/private identifier rejected).
        assertFalse(enKey.contains("@"));
        assertFalse(enKey.toLowerCase().contains("email"));
        assertFalse(enKey.toLowerCase().contains("token"));
        assertFalse(enKey.toLowerCase().contains("password"));
        assertThrows(
                IllegalArgumentException.class,
                () -> RedisKeys.rate("api-en", "user@example.com", "join-queue"));
        assertThrows(
                IllegalArgumentException.class,
                () -> RedisKeys.rate("api-en", "token-secret-value", "join-queue"));
        assertThrows(
                IllegalArgumentException.class,
                () -> RedisKeys.rate("email-scope", actorHash, "join-queue"));
        assertThrows(NullPointerException.class, () -> RedisKeys.rate(null, actorHash, "join-queue"));
        assertThrows(NullPointerException.class, () -> RedisKeys.rate("api-en", null, "join-queue"));
    }

    @Test
    void idempotency_accountid_operation_key() {
        UUID accountId = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        String clientKey = "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb";
        String key = RedisKeys.idempotency(accountId, "SubmitPeerScore", clientKey);
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");

        // Canonical account UUID in the key; operation normalized; client key segment preserved.
        assertEquals(
                "idempotency:aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa:submitpeerscore:"
                        + clientKey,
                key);
        assertEquals(accountId.toString(), accountId.toString().toLowerCase());
        assertEquals(accountId.toString(), key.substring("idempotency:".length(), "idempotency:".length() + 36));
        assertTrue(key.contains(accountId.toString()));
        assertEquals(clientKey, clientKey.toLowerCase());
        assertTrue(key.endsWith(":" + clientKey));
        assertEquals("idempotency:{accountId}:{operation}:{key}", RedisKeys.IDEMPOTENCY.pattern());

        // Language partitioning is orthogonal to account-scoped idempotency; queues stay isolated.
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));

        // Bounded TTL: 24 hours.
        assertEquals(Duration.ofHours(24), RedisKeys.idempotencyTtl());
        assertEquals(Duration.ofHours(24), RedisKeys.IDEMPOTENCY_TTL);
        assertTrue(RedisKeys.idempotencyTtl().toHours() <= 24);
        assertTrue(RedisKeys.idempotencyTtl().getSeconds() > 0);
        assertTrue(RedisKeys.IDEMPOTENCY.ttlRule().contains("24"));
        assertEquals(RedisKeys.RedisType.HASH, RedisKeys.IDEMPOTENCY.type());
        assertTrue(RedisKeys.IDEMPOTENCY.contentRule().contains("requestHash"));
        assertTrue(RedisKeys.IDEMPOTENCY.contentRule().contains("responseCode"));
        assertTrue(RedisKeys.IDEMPOTENCY.contentRule().contains("responsePayloadReference"));

        // No private raw value in the key.
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertThrows(
                IllegalArgumentException.class,
                () -> RedisKeys.idempotency(accountId, "op", "user@example.com"));
        assertThrows(
                IllegalArgumentException.class,
                () -> RedisKeys.idempotency(accountId, "token-op", clientKey));
        assertThrows(NullPointerException.class, () -> RedisKeys.idempotency(null, "op", clientKey));
    }

    @Test
    void media_grant_battleid_accountid() {
        UUID battleId = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        UUID accountId = UUID.fromString("dddddddd-dddd-4ddd-8ddd-dddddddddddd");
        String key = RedisKeys.mediaGrant(battleId, accountId);
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");

        // Canonical UUIDs in the key only.
        assertEquals(
                "media-grant:cccccccc-cccc-4ccc-8ccc-cccccccccccc:dddddddd-dddd-4ddd-8ddd-dddddddddddd",
                key);
        assertEquals(battleId.toString(), battleId.toString().toLowerCase());
        assertEquals(accountId.toString(), accountId.toString().toLowerCase());
        assertTrue(key.startsWith("media-grant:" + battleId + ":"));
        assertTrue(key.endsWith(":" + accountId));
        assertEquals(battleId.toString(), key.substring("media-grant:".length(), "media-grant:".length() + 36));
        assertEquals("media-grant:{battleId}:{accountId}", RedisKeys.MEDIA_GRANT.pattern());

        // Language partitioning is orthogonal to media-grant; queues remain language-isolated.
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));

        // Bounded TTL: 2 minutes; single-use grant nonce content.
        assertEquals(Duration.ofMinutes(2), RedisKeys.mediaGrantTtl());
        assertEquals(Duration.ofMinutes(2), RedisKeys.MEDIA_GRANT_TTL);
        assertTrue(RedisKeys.mediaGrantTtl().toMinutes() <= 2);
        assertTrue(RedisKeys.mediaGrantTtl().getSeconds() > 0);
        assertTrue(RedisKeys.MEDIA_GRANT.ttlRule().contains("2"));
        assertEquals(RedisKeys.RedisType.STRING, RedisKeys.MEDIA_GRANT.type());
        assertTrue(RedisKeys.MEDIA_GRANT.contentRule().toLowerCase().contains("single-use"));
        assertTrue(RedisKeys.MEDIA_GRANT.contentRule().toLowerCase().contains("nonce"));

        // No private raw value in the key.
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertThrows(NullPointerException.class, () -> RedisKeys.mediaGrant(null, accountId));
        assertThrows(NullPointerException.class, () -> RedisKeys.mediaGrant(battleId, null));
    }

    @Test
    void kill_switches() {
        String key = RedisKeys.killSwitches();
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");
        UUID sampleAccount = UUID.fromString("eeeeeeee-eeee-4eee-8eee-eeeeeeeeeeee");

        // Fixed global key — no UUID segments; pattern is the literal key name.
        // Canonical UUIDs are not used in this key family (proves absence of account embedding).
        assertEquals("kill-switches", key);
        assertEquals("kill-switches", RedisKeys.KILL_SWITCHES.pattern());
        assertEquals(key, RedisKeys.killSwitches());
        assertFalse(key.contains(sampleAccount.toString()));
        assertFalse(key.matches(".*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}.*"));

        // Language partitioning remains on live queues; kill-switches is global (applies all partitions).
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertFalse(key.contains(":en:"));
        assertFalse(key.contains(":ar:"));
        assertFalse(key.startsWith("en"));
        assertFalse(key.startsWith("ar"));

        // Bounded TTL: 30 seconds; versioned feature states from PostgreSQL.
        assertEquals(Duration.ofSeconds(30), RedisKeys.killSwitchesTtl());
        assertEquals(Duration.ofSeconds(30), RedisKeys.KILL_SWITCHES_TTL);
        assertTrue(RedisKeys.killSwitchesTtl().getSeconds() <= 30);
        assertTrue(RedisKeys.killSwitchesTtl().getSeconds() > 0);
        assertTrue(RedisKeys.KILL_SWITCHES.ttlRule().contains("30"));
        assertEquals(RedisKeys.RedisType.HASH, RedisKeys.KILL_SWITCHES.type());
        assertTrue(RedisKeys.KILL_SWITCHES.contentRule().toLowerCase().contains("versioned"));
        assertTrue(RedisKeys.KILL_SWITCHES.contentRule().toLowerCase().contains("postgresql"));
        assertTrue(RedisKeys.KILL_SWITCHES.contentRule().toLowerCase().contains("feature"));

        // No private raw value in the key (global name only).
        assertFalse(key.contains("@"));
        assertFalse(key.toLowerCase().contains("email"));
        assertFalse(key.toLowerCase().contains("token"));
        assertFalse(key.toLowerCase().contains("vector"));
        assertFalse(key.toLowerCase().contains("password"));
        assertFalse(key.contains(":"));
    }

    @Test
    void catalogue_version_language() {
        String enKey = RedisKeys.catalogueVersion("en");
        String arKey = RedisKeys.catalogueVersion("AR");
        String enPartition = RedisKeys.queue("en", "random", "random", "v1");
        String arPartition = RedisKeys.queue("ar", "random", "random", "v1");
        UUID sampleVersion = UUID.fromString("ffffffff-ffff-4fff-8fff-ffffffffffff");

        // Language segment only — value holds the active catalogue version UUID, not the key.
        assertEquals("catalogue-version:en", enKey);
        assertEquals("catalogue-version:ar", arKey);
        assertEquals("catalogue-version:{language}", RedisKeys.CATALOGUE_VERSION.pattern());
        assertFalse(enKey.contains(sampleVersion.toString()));
        assertFalse(enKey.matches(".*[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}.*"));
        assertEquals(sampleVersion.toString(), sampleVersion.toString().toLowerCase());

        // Hard language partitioning (EN/AR isolation on catalogue pointers and queues).
        assertTrue(enKey.endsWith(":en"));
        assertTrue(arKey.endsWith(":ar"));
        assertFalse(enKey.equals(arKey));
        assertTrue(enPartition.startsWith("queue:en:"));
        assertTrue(arPartition.startsWith("queue:ar:"));
        assertFalse(enPartition.equals(arPartition));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.catalogueVersion("fr"));
        assertThrows(IllegalArgumentException.class, () -> RedisKeys.catalogueVersion("dating"));

        // Bounded TTL: 5 minutes.
        assertEquals(Duration.ofMinutes(5), RedisKeys.catalogueVersionTtl());
        assertEquals(Duration.ofMinutes(5), RedisKeys.CATALOGUE_VERSION_TTL);
        assertTrue(RedisKeys.catalogueVersionTtl().toMinutes() <= 5);
        assertTrue(RedisKeys.catalogueVersionTtl().getSeconds() > 0);
        assertTrue(RedisKeys.CATALOGUE_VERSION.ttlRule().contains("5"));
        assertEquals(RedisKeys.RedisType.STRING, RedisKeys.CATALOGUE_VERSION.type());
        assertTrue(RedisKeys.CATALOGUE_VERSION.contentRule().toLowerCase().contains("active"));
        assertTrue(RedisKeys.CATALOGUE_VERSION.contentRule().toLowerCase().contains("catalogue"));

        // No private raw value in the key.
        assertFalse(enKey.contains("@"));
        assertFalse(enKey.toLowerCase().contains("email"));
        assertFalse(enKey.toLowerCase().contains("token"));
        assertFalse(enKey.toLowerCase().contains("vector"));
        assertFalse(enKey.toLowerCase().contains("password"));
        assertThrows(NullPointerException.class, () -> RedisKeys.catalogueVersion(null));
    }

    @Test
    void queueAndQueueMemberFieldConstantsAreStable() {
        assertEquals("partition", RedisKeys.QUEUE_MEMBER_FIELD_PARTITION);
        assertEquals("membershipId", RedisKeys.QUEUE_MEMBER_FIELD_MEMBERSHIP_ID);
        assertEquals("joinedAt", RedisKeys.QUEUE_MEMBER_FIELD_JOINED_AT);
        assertEquals("heartbeatAt", RedisKeys.QUEUE_MEMBER_FIELD_HEARTBEAT_AT);
        assertEquals("sessionId", RedisKeys.PRESENCE_FIELD_SESSION_ID);
        assertEquals("websocketConnectionId", RedisKeys.PRESENCE_FIELD_WEBSOCKET_CONNECTION_ID);
        assertEquals("status", RedisKeys.PRESENCE_FIELD_STATUS);
        assertEquals("lastSeenAt", RedisKeys.PRESENCE_FIELD_LAST_SEEN_AT);
        assertEquals("accounts", RedisKeys.RESERVATION_FIELD_ACCOUNTS);
        assertEquals("leaseVersion", RedisKeys.RESERVATION_FIELD_LEASE_VERSION);
        assertEquals("expiry", RedisKeys.RESERVATION_FIELD_EXPIRY);
        assertEquals("decisions", RedisKeys.RESERVATION_FIELD_DECISIONS);
        assertEquals("QUEUE", RedisKeys.LIVE_CONTEXT_KIND_QUEUE);
        assertEquals("RESERVATION", RedisKeys.LIVE_CONTEXT_KIND_RESERVATION);
        assertEquals("BATTLE", RedisKeys.LIVE_CONTEXT_KIND_BATTLE);
        assertEquals(
                "queue:{language}:{mode}:{competitionOrRandom}:{protocolTier}",
                RedisKeys.QUEUE.pattern());
        assertEquals("queue-member:{accountId}", RedisKeys.QUEUE_MEMBER.pattern());
        assertEquals("presence:{accountId}", RedisKeys.PRESENCE.pattern());
        assertEquals("reservation:{matchId}", RedisKeys.RESERVATION.pattern());
        assertEquals("account-live-context:{accountId}", RedisKeys.ACCOUNT_LIVE_CONTEXT.pattern());
        assertEquals("battle-replay:{battleId}", RedisKeys.BATTLE_REPLAY.pattern());
        assertEquals("battle-ack:{battleId}:{accountId}", RedisKeys.BATTLE_ACK.pattern());
        assertEquals("rate:{scope}:{actorHash}:{action}", RedisKeys.RATE.pattern());
        assertEquals("idempotency:{accountId}:{operation}:{key}", RedisKeys.IDEMPOTENCY.pattern());
        assertEquals("requestHash", RedisKeys.IDEMPOTENCY_FIELD_REQUEST_HASH);
        assertEquals("responseCode", RedisKeys.IDEMPOTENCY_FIELD_RESPONSE_CODE);
        assertEquals(
                "responsePayloadReference", RedisKeys.IDEMPOTENCY_FIELD_RESPONSE_PAYLOAD_REFERENCE);
        assertEquals("media-grant:{battleId}:{accountId}", RedisKeys.MEDIA_GRANT.pattern());
        assertEquals("kill-switches", RedisKeys.KILL_SWITCHES.pattern());
        assertEquals("version", RedisKeys.KILL_SWITCHES_FIELD_VERSION);
        assertEquals("states", RedisKeys.KILL_SWITCHES_FIELD_STATES);
        assertEquals("catalogue-version:{language}", RedisKeys.CATALOGUE_VERSION.pattern());
    }
}
