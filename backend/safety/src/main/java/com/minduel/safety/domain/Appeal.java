package com.minduel.safety.domain;

import java.time.Instant;
import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Appeal against a moderation action (KB §15).
 *
 * <p>States: {@code SUBMITTED}, {@code ELIGIBILITY_REVIEW}, {@code IN_REVIEW}, {@code UPHELD},
 * {@code MODIFIED}, {@code OVERTURNED}. Statement content is encrypted at rest.
 */
public record Appeal(
        UUID id,
        UUID moderationActionId,
        UUID appellantAccountId,
        byte[] statementCiphertext,
        String state,
        UUID reviewerId,
        Instant submittedAt,
        Instant decidedAt,
        String decision) {

    public enum State {
        SUBMITTED,
        ELIGIBILITY_REVIEW,
        IN_REVIEW,
        UPHELD,
        MODIFIED,
        OVERTURNED;

        public static State parse(String raw) {
            Objects.requireNonNull(raw, "state");
            return State.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        }

        public boolean isTerminal() {
            return this == UPHELD || this == MODIFIED || this == OVERTURNED;
        }
    }

    public enum Decision {
        UPHOLD,
        MODIFY,
        OVERTURN;

        public static Decision parse(String raw) {
            Objects.requireNonNull(raw, "decision");
            return Decision.valueOf(raw.strip().toUpperCase(Locale.ROOT));
        }
    }

    private static final Set<String> STATES = Set.of(
            "SUBMITTED",
            "ELIGIBILITY_REVIEW",
            "IN_REVIEW",
            "UPHELD",
            "MODIFIED",
            "OVERTURNED");
    private static final Set<String> DECISIONS = Set.of("UPHOLD", "MODIFY", "OVERTURN");

    public Appeal {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(moderationActionId, "moderationActionId");
        Objects.requireNonNull(appellantAccountId, "appellantAccountId");
        Objects.requireNonNull(statementCiphertext, "statementCiphertext");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(submittedAt, "submittedAt");
        statementCiphertext = statementCiphertext.clone();
        state = state.strip().toUpperCase(Locale.ROOT);
        if (decision != null) {
            decision = decision.strip().toUpperCase(Locale.ROOT);
        }
        if (statementCiphertext.length == 0 || !STATES.contains(state)) {
            throw new IllegalArgumentException("statement and appeal state are invalid");
        }
        if (decision != null && !DECISIONS.contains(decision)) {
            throw new IllegalArgumentException("unsupported appeal decision");
        }
        boolean decided = State.parse(state).isTerminal();
        if (decided != (reviewerId != null && decidedAt != null && decision != null)
                || (decidedAt != null && decidedAt.isBefore(submittedAt))) {
            throw new IllegalArgumentException("review fields must agree with appeal state");
        }
        if (decided && decision != null) {
            requireDecisionMatchesState(State.parse(state), Decision.parse(decision));
        }
    }

    public State stateEnum() {
        return State.parse(state);
    }

    public static Appeal submit(
            UUID id,
            UUID moderationActionId,
            UUID appellantAccountId,
            byte[] statementCiphertext,
            Instant submittedAt) {
        return new Appeal(
                id,
                moderationActionId,
                appellantAccountId,
                statementCiphertext,
                State.SUBMITTED.name(),
                null,
                submittedAt,
                null,
                null);
    }

    public Appeal transition(State next) {
        Objects.requireNonNull(next, "next");
        if (!isLegalTransition(stateEnum(), next)) {
            throw new IllegalArgumentException(
                    "illegal appeal transition: " + state + " → " + next);
        }
        if (next.isTerminal()) {
            throw new IllegalArgumentException("use decide(...) for terminal appeal outcomes");
        }
        return new Appeal(
                id,
                moderationActionId,
                appellantAccountId,
                statementCiphertext,
                next.name(),
                reviewerId,
                submittedAt,
                decidedAt,
                decision);
    }

    public Appeal decide(State terminal, UUID reviewerId, Instant decidedAt, Decision decision) {
        Objects.requireNonNull(terminal, "terminal");
        Objects.requireNonNull(reviewerId, "reviewerId");
        Objects.requireNonNull(decidedAt, "decidedAt");
        Objects.requireNonNull(decision, "decision");
        if (!terminal.isTerminal()) {
            throw new IllegalArgumentException("decide requires terminal state");
        }
        if (!isLegalTransition(stateEnum(), terminal) && stateEnum() != State.IN_REVIEW) {
            // Allow decide from IN_REVIEW or ELIGIBILITY_REVIEW via IN_REVIEW path
            if (stateEnum() != State.ELIGIBILITY_REVIEW && stateEnum() != State.IN_REVIEW) {
                throw new IllegalArgumentException(
                        "illegal appeal transition: " + state + " → " + terminal);
            }
        }
        requireDecisionMatchesState(terminal, decision);
        return new Appeal(
                id,
                moderationActionId,
                appellantAccountId,
                statementCiphertext,
                terminal.name(),
                reviewerId,
                submittedAt,
                decidedAt,
                decision.name());
    }

    public static boolean isLegalTransition(State from, State to) {
        Objects.requireNonNull(from, "from");
        Objects.requireNonNull(to, "to");
        return switch (from) {
            case SUBMITTED -> to == State.ELIGIBILITY_REVIEW || to == State.IN_REVIEW;
            case ELIGIBILITY_REVIEW ->
                    to == State.IN_REVIEW
                            || to == State.UPHELD
                            || to == State.MODIFIED
                            || to == State.OVERTURNED;
            case IN_REVIEW -> to == State.UPHELD || to == State.MODIFIED || to == State.OVERTURNED;
            case UPHELD, MODIFIED, OVERTURNED -> false;
        };
    }

    private static void requireDecisionMatchesState(State state, Decision decision) {
        boolean ok = switch (state) {
            case UPHELD -> decision == Decision.UPHOLD;
            case MODIFIED -> decision == Decision.MODIFY;
            case OVERTURNED -> decision == Decision.OVERTURN;
            default -> false;
        };
        if (!ok) {
            throw new IllegalArgumentException(
                    "decision " + decision + " does not match state " + state);
        }
    }

    @Override
    public byte[] statementCiphertext() {
        return statementCiphertext.clone();
    }

    @Override
    public boolean equals(Object candidate) {
        if (this == candidate) {
            return true;
        }
        if (!(candidate instanceof Appeal other)) {
            return false;
        }
        return id.equals(other.id)
                && moderationActionId.equals(other.moderationActionId)
                && appellantAccountId.equals(other.appellantAccountId)
                && Arrays.equals(statementCiphertext, other.statementCiphertext)
                && state.equals(other.state)
                && Objects.equals(reviewerId, other.reviewerId)
                && submittedAt.equals(other.submittedAt)
                && Objects.equals(decidedAt, other.decidedAt)
                && Objects.equals(decision, other.decision);
    }

    @Override
    public int hashCode() {
        return 31 * Objects.hash(
                        id,
                        moderationActionId,
                        appellantAccountId,
                        state,
                        reviewerId,
                        submittedAt,
                        decidedAt,
                        decision)
                + Arrays.hashCode(statementCiphertext);
    }
}
