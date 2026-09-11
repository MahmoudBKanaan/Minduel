# ADR-0041: Exclude social graph, direct messaging, and community UI from V1

- Status: Accepted
- Date: 2026-08-09
- Knowledge-base authority: `Minduel_KB_V2.0.md`, section 2.6 and decision D-040

## Decision

Minduel V1 does not expose a friend/follower graph, public community feed, direct messages, contact-detail exchange, or friend challenges. Participant safety actions (report and block) remain available only in an authoritative battle context.

The Android client must not show functional-looking navigation, screens, or battle actions for these excluded capabilities. Legacy route and model symbols may remain temporarily for source compatibility, but all entry points redirect to an approved V1 destination and no network request is made.

## Consequences

- The Community bottom-navigation destination and battle “Add friend” action are absent.
- Legacy friend routes resolve to Profile and cannot be deep-linked.
- Reintroducing any excluded capability requires a replacement ADR, knowledge-base approval, server authorization/privacy design, moderation coverage, and end-to-end tests.
