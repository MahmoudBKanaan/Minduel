package com.minduel.safety;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.api.model.CreateReportResponse;
import com.minduel.safety.application.ActorContext;
import com.minduel.safety.application.CreateReportCommand;
import com.minduel.safety.application.CreateReportCommand.ContextType;
import com.minduel.safety.application.CreateReportResult;
import com.minduel.safety.application.CreateReportUseCaseImpl;
import com.minduel.safety.application.ReportContextPort;
import com.minduel.safety.application.ReportNoteLogSafety;
import com.minduel.safety.application.SensitiveNoteCipher;
import com.minduel.safety.domain.ModerationCase;
import com.minduel.safety.domain.ModerationCaseRepository;
import com.minduel.safety.domain.PairExclusion;
import com.minduel.safety.domain.PairExclusionRepository;
import com.minduel.safety.domain.Report;
import com.minduel.safety.domain.ReportRepository;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Ticket 1395: report note security — encryption at rest, Unicode grapheme limits, API output
 * exclusion and ordinary log redaction (KB VAL report note / NFR-012).
 */
@DisplayName("1395 ReportNoteSecurity")
final class ReportNoteSecurityTest {
    private static final Instant T0 = Instant.parse("2026-07-28T17:00:00Z");
    private static final Clock CLOCK = Clock.fixed(T0, ZoneOffset.UTC);
    private static final byte[] KEY = new byte[] {11, 22, 33, 44, 55};

    private SensitiveNoteCipher cipher;
    private InMemoryReports reports;
    private CreateReportUseCaseImpl useCase;
    private UUID reporter;
    private UUID target;
    private UUID targetParticipant;

    @BeforeEach
    void setUp() {
        cipher = SensitiveNoteCipher.memoryXorStub(KEY);
        reports = new InMemoryReports();
        StubContext contexts = new StubContext();
        useCase = new CreateReportUseCaseImpl(
                reports,
                new InMemoryPairs(),
                new InMemoryCases(),
                contexts,
                cipher,
                CLOCK);
        reporter = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
        target = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");
        targetParticipant = UUID.fromString("11111111-1111-1111-1111-111111111111");
        contexts.map(targetParticipant, target);
        contexts.allowAll = true;
    }

    @Test
    void encryptsNoteSoPlaintextIsNeverPersisted() {
        String note = "harassment details — do not log me";
        byte[] ciphertext = cipher.encrypt(note);

        assertNotNull(ciphertext);
        assertTrue(ciphertext.length > 0);
        String asUtf8 = new String(ciphertext, StandardCharsets.UTF_8);
        assertFalse(asUtf8.contains("harassment"));
        assertFalse(asUtf8.contains("do not log me"));
        // Not equal to raw UTF-8 of the plaintext
        assertFalse(Arrays.equals(note.getBytes(StandardCharsets.UTF_8), ciphertext));
    }

    @Test
    void blankNoteEncryptsToNullAndIsNotStored() {
        assertNull(cipher.encrypt(""));
        assertNull(cipher.encrypt("   "));
        assertNull(cipher.encrypt(null));

        CreateReportResult result = useCase.create(
                command(""),
                actor(reporter));
        Report stored = reports.findById(result.reportId()).orElseThrow();
        assertNull(stored.noteCiphertext());
    }

    @Test
    void useCasePersistsOnlyCiphertextNeverPlaintextBytes() {
        String note = "sensitive witness statement 🔒";
        CreateReportResult result = useCase.create(command(note), actor(reporter));
        Report stored = reports.findById(result.reportId()).orElseThrow();

        assertNotNull(stored.noteCiphertext());
        assertFalse(new String(stored.noteCiphertext(), StandardCharsets.UTF_8).contains("witness"));
        assertFalse(Arrays.equals(note.getBytes(StandardCharsets.UTF_8), stored.noteCiphertext()));
    }

    @Test
    void unicodeGraphemeLimitAllows1000AndRejects1001() {
        String exactly1000 = "a".repeat(1000);
        CreateReportCommand ok =
                new CreateReportCommand(
                        "HARASSMENT",
                        ContextType.PROFILE,
                        null,
                        targetParticipant,
                        exactly1000,
                        false,
                        "create-report-note-ok001");
        assertEquals(exactly1000, ok.note());

        String over = "a".repeat(1001);
        assertThrows(
                IllegalArgumentException.class,
                () -> new CreateReportCommand(
                        "HARASSMENT",
                        ContextType.PROFILE,
                        null,
                        targetParticipant,
                        over,
                        false,
                        "create-report-note-over01"));

        // Multi-codepoint emoji = one grapheme cluster each
        String emoji1000 = "😀".repeat(1000);
        CreateReportCommand emojiOk =
                new CreateReportCommand(
                        "SPAM",
                        ContextType.PROFILE,
                        null,
                        targetParticipant,
                        emoji1000,
                        false,
                        "create-report-note-emoji1");
        assertEquals(emoji1000, emojiOk.note());

        String emoji1001 = "😀".repeat(1001);
        assertThrows(
                IllegalArgumentException.class,
                () -> new CreateReportCommand(
                        "SPAM",
                        ContextType.PROFILE,
                        null,
                        targetParticipant,
                        emoji1001,
                        false,
                        "create-report-note-emoji2"));
    }

    @Test
    void arabicAndCombiningUnicodeWithinLimitAreAccepted() {
        String arabic = "محتوى التقرير ".repeat(50); // well under 1000 graphemes
        CreateReportCommand cmd =
                new CreateReportCommand(
                        "HATE",
                        ContextType.PROFILE,
                        null,
                        targetParticipant,
                        arabic,
                        false,
                        "create-report-note-ar0001");
        assertTrue(cmd.note().contains("محتوى"));
    }

    @Test
    void apiResponseAndResultExcludeNoteFields() {
        List<String> responseFields =
                Arrays.stream(CreateReportResponse.class.getRecordComponents())
                        .map(RecordComponent::getName)
                        .toList();
        assertFalse(responseFields.contains("note"));
        assertFalse(responseFields.contains("noteCiphertext"));
        assertFalse(responseFields.contains("notePlaintext"));

        List<String> resultFields =
                Arrays.stream(CreateReportResult.class.getRecordComponents())
                        .map(RecordComponent::getName)
                        .toList();
        assertFalse(resultFields.contains("note"));
        assertTrue(resultFields.contains("reportId"));
    }

    @Test
    void ordinaryLogsExcludeReportNotePlaintext() {
        String note = "private allegation text XYZ123";
        CreateReportResult result = useCase.create(command(note), actor(reporter));
        String logLine = ReportNoteLogSafety.submittedEvent(
                result.reportId(), reporter, "HARASSMENT");

        assertTrue(logLine.contains(result.reportId().toString()));
        assertTrue(logLine.toLowerCase(Locale.ROOT).contains("reasoncode=harassment"));
        assertFalse(ReportNoteLogSafety.appearsToContainNotePlaintext(logLine, note));
        assertFalse(logLine.contains("XYZ123"));
        assertFalse(logLine.contains("allegation"));
    }

    private CreateReportCommand command(String note) {
        return new CreateReportCommand(
                "HARASSMENT",
                ContextType.PROFILE,
                null,
                targetParticipant,
                note,
                false,
                "create-report-note-sec01");
    }

    private static ActorContext actor(UUID accountId) {
        return new ActorContext(UUID.randomUUID(), Optional.of(accountId), "test");
    }

    private static final class StubContext implements ReportContextPort {
        private final Map<UUID, UUID> participants = new ConcurrentHashMap<>();
        boolean allowAll;

        void map(UUID participantId, UUID accountId) {
            participants.put(participantId, accountId);
        }

        @Override
        public Optional<UUID> resolveTargetAccountId(UUID targetParticipantId) {
            return Optional.ofNullable(participants.get(targetParticipantId));
        }

        @Override
        public boolean canReportInBattle(UUID reporterAccountId, UUID battleId, UUID targetAccountId) {
            return allowAll;
        }

        @Override
        public boolean canReportInHistory(UUID reporterAccountId, UUID battleId, UUID targetAccountId) {
            return allowAll;
        }

        @Override
        public boolean canReportProfile(UUID reporterAccountId, UUID targetAccountId) {
            return allowAll;
        }
    }

    private static final class InMemoryReports implements ReportRepository {
        private final Map<UUID, Report> byId = new ConcurrentHashMap<>();

        @Override
        public Report submit(Report report) {
            byId.put(report.id(), report);
            return report;
        }

        @Override
        public Optional<Report> findById(UUID id) {
            return Optional.ofNullable(byId.get(id));
        }

        @Override
        public List<Report> findTargetReports(UUID targetAccountId) {
            return List.of();
        }

        @Override
        public List<Report> findModerationQueue(String status, String severity) {
            return List.of();
        }

        @Override
        public boolean transition(UUID reportId, String expectedStatus, String nextStatus, String severity) {
            return false;
        }
    }

    private static final class InMemoryPairs implements PairExclusionRepository {
        @Override
        public PairExclusion record(PairExclusion exclusion) {
            return exclusion;
        }

        @Override
        public Optional<PairExclusion> findById(UUID id) {
            return Optional.empty();
        }

        @Override
        public Optional<PairExclusion> findActivePair(UUID accountLow, UUID accountHigh) {
            return Optional.empty();
        }

        @Override
        public List<PairExclusion> findActiveForAccount(UUID accountId, Instant at) {
            return List.of();
        }

        @Override
        public List<PairExclusion> findSourceCaseExclusions(UUID sourceCaseId) {
            return List.of();
        }

        @Override
        public boolean deactivate(UUID id, Instant expectedCreatedAt) {
            return false;
        }
    }

    private static final class InMemoryCases implements ModerationCaseRepository {
        @Override
        public ModerationCase open(ModerationCase moderationCase) {
            return moderationCase;
        }

        @Override
        public Optional<ModerationCase> findById(UUID id) {
            return Optional.empty();
        }

        @Override
        public Optional<ModerationCase> findByPrimaryReportId(UUID primaryReportId) {
            return Optional.empty();
        }

        @Override
        public List<ModerationCase> findQueue(String state, String priority) {
            return List.of();
        }

        @Override
        public List<ModerationCase> findAssignedCases(UUID assignedTo, String state) {
            return List.of();
        }

        @Override
        public boolean transition(
                UUID caseId,
                long expectedVersion,
                String expectedState,
                String nextState,
                String priority,
                UUID assignedTo,
                Instant dueAt,
                Instant closedAt) {
            return false;
        }
    }
}
