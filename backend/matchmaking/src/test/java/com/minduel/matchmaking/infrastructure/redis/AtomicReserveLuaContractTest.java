package com.minduel.matchmaking.infrastructure.redis;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/**
 * Contract test for the atomic reservation Lua script (KB §11.6). Does not execute Redis; asserts
 * the script document encodes the required atomic steps and key/argument layout.
 */
class AtomicReserveLuaContractTest {
    private static final Path SCRIPT =
            Path.of("src", "main", "resources", "redis", "atomic_reserve.lua");

    @Test
    void scriptRevalidatesMembersLiveContextEligibilityThenReservesAtomically() throws IOException {
        String lua = Files.readString(SCRIPT);
        String lower = lua.toLowerCase(Locale.ROOT);

        assertThat(Files.exists(SCRIPT)).isTrue();
        assertThat(lua).isNotBlank();

        // KEY layout: queue, both queue-members, both live-contexts, reservation, eligibility token.
        assertThat(lower).contains("keys[1]");
        assertThat(lower).contains("keys[2]");
        assertThat(lower).contains("keys[3]");
        assertThat(lower).contains("keys[4]");
        assertThat(lower).contains("keys[5]");
        assertThat(lower).contains("keys[6]");
        assertThat(lower).contains("keys[7]");
        assertThat(lower).contains("queue-member");
        assertThat(lower).contains("account-live-context");
        assertThat(lower).contains("reservation");
        assertThat(lower).contains("eligibility");

        // Revalidate both queue members (sorted-set membership + partition field).
        assertThat(lower).contains("zscore");
        assertThat(lower).contains("hget");
        assertThat(lower).contains("partition");
        assertThat(lower).contains("not_in_queue");
        assertThat(lower).contains("partition_mismatch");

        // Revalidate both live-context keys.
        assertThat(lower).contains("live_context_mismatch");
        assertThat(lua).contains("GET");

        // Block/safety eligibility token.
        assertThat(lower).contains("eligibility_failed");

        // Remove both members atomically within the script.
        assertThat(lower).contains("zrem");
        assertThat(lower).contains("del");

        // Set reservation hash fields and TTL.
        assertThat(lower).contains("hset");
        assertThat(lower).contains("accounts");
        assertThat(lower).contains("leaseversion");
        assertThat(lower).contains("expiry");
        assertThat(lower).contains("decisions");
        assertThat(lower).contains("expire");

        // Set both live contexts to RESERVATION:{matchId}.
        assertThat(lua).contains("RESERVATION:");
        assertThat(lower).contains("set");

        // Failure if reservation already exists; success envelope.
        assertThat(lower).contains("reservation_exists");
        assertThat(lua).contains("\"OK\"");

        // No private raw value material in the script itself.
        assertThat(lower).doesNotContain("password");
        assertThat(lower).doesNotContain("@example");
        assertThat(lower).doesNotContain("bearer ");
    }

    @Test
    void scriptDocumentsCanonicalArgvContract() throws IOException {
        String lua = Files.readString(SCRIPT);
        assertThat(lua).contains("ARGV[1]");
        assertThat(lua).contains("ARGV[2]");
        assertThat(lua).contains("ARGV[3]");
        assertThat(lua).contains("ARGV[6]");
        assertThat(lua).contains("ARGV[7]");
        assertThat(lua).contains("ARGV[10]");
        assertThat(lua).contains("ARGV[11]");
        assertThat(lua).contains("ARGV[12]");
        assertThat(lua.toLowerCase(Locale.ROOT)).contains("canonical uuid");
    }
}
