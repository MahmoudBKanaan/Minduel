# Minduel Construction Manual Acceptance

## Acceptance

This repository accepts the fixed construction decisions below as binding implementation constraints. They are copied verbatim from the normative Minduel Knowledge Base Version 2.0, Section 1, “Executive decision summary.”

Every contributor, reviewer, automated control and release approver SHALL treat D-001 through D-040 as fixed decisions. A fixed decision MUST NOT be changed, contradicted, bypassed or silently reinterpreted unless both of the following are completed and approved before the change is implemented or released:

1. An Architecture Decision Record (ADR) that identifies the affected decision ID, explains the proposed change and its consequences, records the required reviewers and approvals, and links the implementation, tests, evidence and release gate.
2. An update to the normative Minduel Knowledge Base that changes the affected decision and its dependent requirements, policies, architecture, tests, traceability records and release gates.

An ADR alone does not amend a fixed decision. A Knowledge Base edit without the corresponding approved ADR does not authorize implementation. Until both approvals exist, the verbatim decisions below remain controlling; conflicts SHALL be resolved in their favour.

## Fixed construction decisions — verbatim copy

<!-- VERBATIM SOURCE START: Minduel Knowledge Base Version 2.0, Section 1 -->
# 1. Executive decision summary

Minduel is a pseudonymous, adult-only, real-time, two-person audio competition platform. It creates a versioned 32-dimensional Affinity Vector from a structured binary assessment, matches compatible participants within one language, recommends or accepts a competition, selects ten aligned questions, coordinates a server-authoritative battle, uses reciprocal peer scoring, applies concealed fairness strikes, determines the result and awards bounded progression experience to the winner.

| **ID** | **Decision**                | **Normative outcome**                                                                                                                                                                                         |
|--------|-----------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| D-001  | Product identity            | Minduel is a game and social-conversation product, not a medical, psychological, diagnostic, employment, credit, insurance, legal or educational assessment.                                                  |
| D-002  | Identity                    | The service is pseudonymous, not anonymous. Public alias and curated avatar are separated from private account identity.                                                                                      |
| D-003  | Age                         | Commercial live interaction is restricted to adults aged 18 or older unless a separate child-safety and legal programme is approved.                                                                          |
| D-004  | Languages                   | Version 1 supports English and Arabic. Every queue, match, battle and content version has exactly one language.                                                                                               |
| D-005  | Assessment                  | The 100 binary answers create a versioned Affinity Vector, not a personality diagnosis.                                                                                                                       |
| D-006  | Vector dimensions           | Affinity Vector Version 1 contains exactly 32 dimensions with values in \[-1,1\] and confidence in \[0,1\].                                                                                                   |
| D-007  | Sensitive data              | Protected and sensitive demographic attributes are not similarity weights. Visibility and matching-use permission are separate.                                                                               |
| D-008  | Matching objective          | Matching optimises safe conversational compatibility, waiting fairness and network viability, not maximum identity.                                                                                           |
| D-009  | Competition recommendation  | Random matches receive four diverse pair-aligned competition options; competition-canvas matches use the already selected competition.                                                                        |
| D-010  | Scoring                     | Answers are scored only by the opponent. No AI model, ASR service or generated answer key determines the score.                                                                                               |
| D-011  | Score reveal                | Both peer scores are locked before either received score is revealed.                                                                                                                                         |
| D-012  | Fairness strikes            | Each explicit Unfair response creates one strike against the scorer. Strike counts remain hidden until the result page.                                                                                       |
| D-013  | Penalty                     | Three or more strikes cause one 10-point deduction. Five or more strikes cause automatic loss, but the battle continues through all ten rounds unless otherwise terminated.                                   |
| D-014  | Double disqualification     | If both participants receive at least five strikes, the battle result is double disqualification and neither receives experience.                                                                             |
| D-015  | Experience                  | Only the winner receives experience equal to adjusted competition score multiplied by 0.01, capped at a lifetime total of 1000.                                                                               |
| D-016  | Titles                      | Ten titles are derived from 100-point experience bands, from Starter to Master Player.                                                                                                                        |
| D-017  | Server authority            | The server owns queue membership, reservations, battle state, timers, scores, strikes, result and experience. Clients submit idempotent commands and render state.                                            |
| D-018  | Protocols                   | REST is used for durable resources, WebSocket for live control and WebRTC/LiveKit for audio. REST and WebSocket never carry live audio.                                                                       |
| D-019  | Media privacy               | Calls are not recorded. Answer audio is not uploaded for scoring. Production media uses encrypted WebRTC and approved regional infrastructure.                                                                |
| D-020  | Backend                     | Start with a modular Spring Boot monolith. Split services only after measured scale or ownership evidence.                                                                                                    |
| D-021  | Data                        | PostgreSQL is the durable system of record; pgvector supports vector retrieval; Redis is limited to ephemeral queues, presence, leases, rate limits and coordination.                                         |
| D-022  | Android architecture        | Production uses a Compose-first single-activity architecture. A separate academic build flavour may expose coarse Activity entry points without duplicating business logic.                                   |
| D-023  | Content                     | Only reviewed, versioned, bilingual and safety-classified content may become active.                                                                                                                          |
| D-024  | Safety                      | Mute, leave, report and block are available throughout live interaction. Blocking is immediate and prevents future matching.                                                                                  |
| D-025  | Moderation                  | A staffed moderation operation, appeals process, abuse analytics and emergency escalation are launch requirements.                                                                                            |
| D-026  | Privacy jurisdiction        | Saudi PDPL is the primary legal baseline for the first launch. Cross-border processing requires documented risk assessment and approved safeguards.                                                           |
| D-027  | Data minimisation           | Exact location, call recordings and unnecessary identity attributes are not collected.                                                                                                                        |
| D-028  | Security standard           | Backend controls target OWASP ASVS 5.0.0 Level 2 with selected Level 3 controls; mobile controls target OWASP MASVS and MASTG evidence.                                                                       |
| D-029  | Secure development          | The SDLC adopts NIST SSDF 1.1 as the final stable baseline and tracks later revisions separately.                                                                                                             |
| D-030  | Input validation            | All external input is untrusted and validated against a central field-level contract on both transport and domain boundaries.                                                                                 |
| D-031  | DDoS and abuse              | Production uses layered edge, API, WebSocket, queue, LiveKit and TURN admission controls with emergency kill switches.                                                                                        |
| D-032  | Availability                | Application APIs target 99.9% monthly availability; media follows the contracted or internally measured SLO.                                                                                                  |
| D-033  | Primary region              | The default production deployment is in Saudi Arabia or another explicitly approved region that meets latency, residency and transfer requirements.                                                           |
| D-034  | LiveKit topology            | The default is self-hosted regional LiveKit; a managed provider may replace it only after residency, security, contractual and cost approval.                                                                 |
| D-035  | E2EE                        | Transport encryption is mandatory. Application-level media E2EE is required for commercial release unless an approved security/privacy ADR documents a stronger operational reason and equivalent safeguards. |
| D-036  | Retention                   | Retention is purpose-specific, automated, auditable and defined in Section 5; no indefinite operational retention is permitted.                                                                               |
| D-037  | Commercial release          | No public launch occurs without completed DPIA, legal review, penetration test, load test, abuse test, moderation staffing, backup restore, incident exercise and bilingual validation.                       |
| D-038  | Technology baseline         | Baseline versions are recorded for reproducibility, while patch updates remain controlled through dependency policy.                                                                                          |
| D-039  | Academic scope              | The university submission may demonstrate a production-shaped vertical slice and must not claim that unperformed commercial validation is complete.                                                           |
| D-040  | No silent feature expansion | Video, group rooms, direct messaging, minors, cash wagering, public feeds and unreviewed generative content remain out of scope until separately approved.                                                    |

<!-- VERBATIM SOURCE END -->

