# Minduel

## Product, Architecture, Security, Legal, Operations and Implementation Knowledge Base

**Single Source of Truth — Version 2.0**

| **Document attribute**      | **Value**                                                                              |
|-----------------------------|----------------------------------------------------------------------------------------|
| Status                      | Production engineering baseline; public launch prohibited until all release gates pass |
| Version                     | 2.0                                                                                    |
| Baseline date               | 18 July 2026                                                                           |
| Primary platform            | Android                                                                                |
| Supported languages         | English and Arabic                                                                     |
| Primary launch jurisdiction | Kingdom of Saudi Arabia                                                                |
| Classification              | Internal project specification                                                         |
| Supersedes                  | Minduel Knowledge Base Version 1.0                                                     |
| Scoring model               | Reciprocal peer scoring; no AI answer scoring and no scoring transcription             |

| This document is the normative engineering source of truth. It is not evidence that the system has been implemented, tested, certified or legally approved. Any conflict in code, backlog, design, policy or presentation must be resolved through an approved Architecture Decision Record and a controlled update to this document. |
|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|

# Contents

| **Section** | **Subject**                                                            |
|-------------|------------------------------------------------------------------------|
| 0           | Document governance and normative conventions                          |
| 1           | Executive decision summary                                             |
| 2           | Product vision, scope and boundaries                                   |
| 3           | Stakeholders, ownership and governance                                 |
| 4           | Legal, policy and regulatory design                                    |
| 5           | Privacy architecture and data lifecycle                                |
| 6           | Functional requirements                                                |
| 7           | Core business rules                                                    |
| 8           | User journeys, screen catalogue and visual-system requirements         |
| 9           | Non-functional requirements and service objectives                     |
| 10          | Affinity assessment and vector model                                   |
| 11          | Matchmaking algorithm                                                  |
| 12          | Competition recommendation and question selection                      |
| 13          | Competition and question catalogue                                     |
| 14          | Battle protocol, peer scoring, strikes and progression                 |
| 15          | Trust, safety, moderation and appeals                                  |
| 16          | Anti-spam, automation, collusion and progression-fraud controls        |
| 17          | Input validation, canonicalisation and error handling                  |
| 18          | DDoS, resource-exhaustion and availability protection                  |
| 19          | Security architecture and threat model                                 |
| 20          | System and software architecture                                       |
| 21          | Android application architecture                                       |
| 22          | Backend, API and real-time contracts                                   |
| 23          | Data model and database integrity                                      |
| 24          | Real-time audio and media architecture                                 |
| 25          | Administration, moderation and privacy operations portal               |
| 26          | Notifications and communications                                       |
| 27          | Deployment, infrastructure and DevOps                                  |
| 28          | CI/CD, release engineering and software supply chain                   |
| 29          | Observability, service management and incident response                |
| 30          | Performance, capacity and load engineering                             |
| 31          | Enterprise-grade test strategy and quality gates                       |
| 32          | Backup, disaster recovery and business continuity                      |
| 33          | Analytics, experimentation and algorithm governance                    |
| 34          | Accessibility, bilingual quality and inclusive design                  |
| 35          | Customer support, content operations and service policy                |
| 36          | Delivery roadmap from academic vertical slice to commercial production |
| 37          | Process model, backlog governance and Definition of Done               |
| 38          | IU academic deliverables and oral project report                       |
| 39          | Risk register, architecture decisions and unresolved commercial facts  |
| 40          | Commercial production release gates                                    |
| Appendix A  | Version 1 configuration defaults                                       |
| Appendix B  | Progression title catalogue                                            |
| Appendix C  | Standard error and rejection catalogue                                 |
| Appendix D  | Proposed retention schedule requiring legal approval                   |
| Appendix E  | Traceability and controlled artefacts                                  |
| Appendix F  | Recommended repository structure                                       |
| Appendix G  | Authoritative references and standards                                 |
| Appendix H  | Version 1 correction closure statement                                 |

Page numbers are intentionally omitted from this static contents table because pagination may change when controlled artefacts or approvals are added. Word navigation uses the document heading hierarchy.

# 0. Document governance and normative conventions

## 0.1 Source basis and correction scope

Version 2.0 was produced by analysing the complete Version 1.0 knowledge base and the complete 168-item correction directive. Version 1.0 contained valuable product, architecture, privacy, security and academic material, but it also contained a central contradiction: most sections described AI-assisted speech scoring while the battle section had already been replaced with reciprocal peer scoring. Version 2.0 resolves that contradiction and expands the specification in the areas that were previously incomplete: legal closure, input validation, anti-spam controls, DDoS resilience, performance budgets, load models, enterprise testing, operational ownership and commercial release gates.

| **Source**                                            | **Role in Version 2.0**                                                                                                                  | **Normative treatment**                                                                  |
|-------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------|
| Knowledge Base Version 1.0                            | Source for product vision, affinity model, matching, real-time audio, architecture, privacy, security, testing and academic requirements | Retained only where consistent with peer scoring and current production requirements     |
| KB Correction document                                | Defines removal of AI scoring and addition of peer scoring, hidden strikes, progression and governance corrections                       | All 168 correction instructions are implemented or converted into explicit release gates |
| Current official standards and platform documentation | Security, Android, Spring, privacy and app-store baselines                                                                               | Referenced by stable version or by policy-controlled current-version rule                |

## 0.2 Normative language

| **Keyword**          | **Meaning**                                                                                                |
|----------------------|------------------------------------------------------------------------------------------------------------|
| MUST / SHALL         | Mandatory for the stated scope. A deviation requires an approved ADR, risk acceptance and document update. |
| MUST NOT / SHALL NOT | Prohibited.                                                                                                |
| SHOULD               | Expected unless a documented and approved reason justifies another approach.                               |
| SHOULD NOT           | Normally prohibited unless a documented and approved reason exists.                                        |
| MAY                  | Optional within the stated constraints.                                                                    |
| RELEASE GATE         | A condition that must be objectively evidenced before commercial rollout.                                  |

## 0.3 Document precedence

> 1\. Applicable law, regulator orders and app-store policies take precedence over this document.
>
> 2\. Approved security, privacy and safety incident controls may temporarily override normal product behaviour.
>
> 3\. This Version 2.0 supersedes Version 1.0.
>
> 4\. Approved ADRs may refine this document only when the KB is updated in the same controlled change.
>
> 5\. Code, tests, diagrams, backlog items and UI designs that conflict with this document are non-conforming until corrected.

## 0.4 Change control and traceability

- Every functional requirement uses an FR identifier; every business rule uses a BR identifier; every non-functional requirement uses an NFR identifier.

- Security requirements use SEC identifiers, privacy requirements use PRIV identifiers, validation rules use VAL identifiers, operational requirements use OPS identifiers and release gates use RG identifiers.

- Each production backlog item must reference one or more requirement identifiers and one or more tests.

- Historical battles retain the versions of the assessment, vector, matching, competition, question, peer-scoring and progression rules that governed them.

- The repository must contain a machine-readable traceability matrix linking requirement, implementation, test, evidence and release status.

## 0.5 Version history

| **Version** | **Date**     | **Status**       | **Summary**                                                                                                                                   |
|-------------|--------------|------------------|-----------------------------------------------------------------------------------------------------------------------------------------------|
| 1.0         | 18 July 2026 | Superseded       | Academic and engineering baseline; internally inconsistent because AI-scoring sections remained after peer scoring was introduced.            |
| 2.0         | 18 July 2026 | Current baseline | Peer-scoring architecture, production legal/security/validation/resilience expansion, current technology baseline and complete release gates. |

| **Production gate:** Public release is prohibited until every applicable release gate in Section 40 has objective evidence and written approval from Product, Engineering, Security, Privacy/Legal, Trust and Safety, and Operations. |
|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|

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

## 1.1 Technology baseline as of 18 July 2026

| **Layer**               | **Baseline**                                                                                                                  | **Policy**                                                                                |
|-------------------------|-------------------------------------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------|
| Android language and UI | Kotlin 2.4.10; Jetpack Compose; Material 3                                                                                    | Use stable patch releases; no dynamic dependency versions.                                |
| Android build           | Android Gradle Plugin 9.3.0; Gradle compatible with the selected AGP; Android Studio Quail 2                                  | Compile and target the current stable API and current Google Play requirement at release. |
| Android architecture    | Navigation 3 or current stable navigation, ViewModel, Coroutines/Flow, Hilt, Room, DataStore, WorkManager, Credential Manager | Production app remains Compose-first and UDF-based.                                       |
| Backend runtime         | Java 25 LTS                                                                                                                   | Use a supported vendor distribution and current security patches.                         |
| Backend framework       | Spring Boot 4.1.x, Spring Security, Data JPA, Bean Validation, Flyway, WebSocket, Micrometer, OpenTelemetry                   | Patch upgrades are mandatory after compatibility and regression testing.                  |
| Data                    | Supported PostgreSQL major with pgvector; supported Redis major                                                               | Do not use end-of-life versions.                                                          |
| Media                   | Current stable LiveKit and WebRTC stack with TURN UDP/TLS fallback                                                            | Pin and test versions; do not silently auto-upgrade media nodes.                          |
| Delivery                | Docker/Compose for local and academic environments; infrastructure as code and managed deployment controls for production     | Kubernetes is optional and must be justified by operational scale.                        |

## 1.2 Product success definition

Minduel succeeds when two eligible adults in the same language can discover or select an appropriate competition, be matched safely and fairly, establish stable encrypted audio, complete ten synchronised rounds, exchange concealed peer scores, confirm fairness without retaliation, finish with an authoritative result, receive correct progression, recover from ordinary network changes and use immediate safety controls. Catalogue size, raw session count and engagement are not success metrics when safety, fairness or privacy deteriorate.

<img src="Minduel_Knowledge_Base_V2.0_assets/media/image1.png" title="Minduel system context diagram showing participants, administrators, application backend, LiveKit media, data services and external identity and notification providers" style="width:6.61417in;height:2.40573in" alt="Minduel system context diagram showing participants, administrators, application backend, LiveKit media, data services and external identity and notification providers." />

*Figure 1 — Minduel system context after removal of AI answer scoring*

# 2. Product vision, scope and boundaries

## 2.1 Vision

Create a safe, intellectually engaging and culturally respectful way for two compatible adults to meet through structured, pseudonymous voice competition.

## 2.2 Problem statement

Unstructured stranger-chat products create weak topic relevance, high safety uncertainty and little protection against harassment. Static personality reports do not create a live social experience. Minduel combines a transparent affinity representation, language-isolated real-time matching, curated competition content, symmetric speaking order, peer scoring, concealed fairness feedback and immediate safety controls.

## 2.3 Participant value

- Fast access to a structured conversation with a compatible available partner.

- Low public identity exposure through alias and curated avatar.

- A repeatable ten-round structure that reduces awkwardness and provides clear turn-taking.

- User control over profile visibility, matching use, language and content boundaries.

- A playful result and bounded progression without monetary wagering.

- Immediate mute, leave, report and block controls.

## 2.4 Product principles

| **Principle**                     | **Normative interpretation**                                                                                                  |
|-----------------------------------|-------------------------------------------------------------------------------------------------------------------------------|
| Conversation before score         | The scoring mechanic creates structure but must not dominate, shame or diagnose.                                              |
| Pseudonymity with accountability  | The opponent sees a minimal public identity while the service retains enough private identity and evidence to enforce safety. |
| Specific consent                  | Affinity profiling and matching use are separate required decisions for the core experience; visibility, optional analytics and microphone access remain separately controlled. |
| Server authority                  | No client decides state, result, strikes or experience.                                                                       |
| Bilingual equality                | Arabic content is independently authored or professionally reviewed; it is not an automatic translation afterthought.         |
| Explainability without disclosure | Match and content explanations are understandable but never reveal another person’s private traits.                           |
| Safety before growth              | A larger queue never justifies bypassing blocks, age, language, content boundaries or moderation capacity.                    |
| Delete by design                  | User data can be exported, corrected, withdrawn, deleted or anonymised without corrupting integrity records.                  |
| Measured architecture             | The modular monolith remains until profiling proves a need to split.                                                          |
| No hidden scoring AI              | Peer scoring is visible and understandable; the system does not secretly infer an answer score from voice.                    |

## 2.5 Version 1 commercial scope

- Android participant application.

- English and Arabic.

- Adult-only accounts and live matching.

- Passkeys and Sign in with Google through Credential Manager; email magic link may be retained as a controlled fallback.

- Public alias and curated avatar; no user-uploaded profile images in Version 1.

- One 100-item binary assessment content pack after validation.

- Thirty-two-dimensional Affinity Vector.

- Competition canvas and accessible list/search.

- Random affinity matching and competition-specific queues.

- Four competition recommendations for random matches.

- Ten-question, two-person encrypted audio battles.

- Reciprocal peer scoring, concealed fairness strikes and winner progression.

- Profile, history, privacy, export, deletion, report and block.

- Administration portal for content, moderation, privacy operations, feature flags and audits.

## 2.6 Explicit non-goals

- Dating or romantic partner discovery.

- Matching based on gender or other protected attributes.

- Clinical diagnosis, mental-health advice, IQ testing or employment assessment.

- Video, live streaming, group rooms or call recording.

- Public social feed, follower graph, direct messaging or contact-detail exchange.

- Users under 18.

- Cash prizes, monetary wagering or gambling.

- Unreviewed generative publication of questions or competitions.

- Selling private traits or using them for behavioural advertising.

- Training third-party models on user speech, scores or vectors.

## 2.7 Terminology

| **Term**            | **Definition**                                                                                                       |
|---------------------|----------------------------------------------------------------------------------------------------------------------|
| Account identity    | Private authentication and policy-enforcement identity; never displayed to an opponent.                              |
| Participant         | An adult user eligible to join live queues.                                                                          |
| Alias               | Public pseudonymous display name subject to content and rate-limit rules.                                            |
| Affinity assessment | Versioned binary questionnaire used to estimate conversational preferences.                                          |
| Affinity Vector     | Thirty-two-dimensional versioned representation used for matching and recommendation; not a diagnosis.               |
| Competition         | Versioned topic/game category with metadata, safety classification, vector and question pool.                        |
| Question            | Versioned localised prompt with scoring guidance, difficulty, tags, safety metadata and affinity target.             |
| Queue               | Ephemeral waiting set scoped by language, mode, protocol and optional competition version.                           |
| Match               | Atomic reservation of two eligible participants before battle creation.                                              |
| Battle              | Server-authoritative session containing connection, optional competition negotiation, ten rounds and final result.   |
| Round               | One question, two answer turns, two concealed peer scores, reveal, two fairness responses, discussion and readiness. |
| Peer score          | Integer from 0 to 10 assigned by the opponent to an answer.                                                          |
| Fairness response   | Fair or Unfair decision made by the participant who received a peer score.                                           |
| Strike              | One server-recorded fairness signal against the scorer after an explicit Unfair response.                            |
| Raw score           | Sum of ten peer scores before strike penalty.                                                                        |
| Adjusted score      | Raw score minus the single 10-point penalty when strikes are at least three, clamped to zero.                        |
| Automatic loss      | Result override when a participant receives five or more strikes.                                                    |
| Experience          | Winner-only progression value calculated as adjusted score multiplied by 0.01.                                       |
| Block               | Immediate persistent prevention of future matching between two accounts.                                             |
| Report              | Safety record containing reason, battle context and optional text, without default audio evidence.                   |

# 3. Stakeholders, ownership and governance

| **Role**                     | **Accountability**                                                                                                                   |
|------------------------------|--------------------------------------------------------------------------------------------------------------------------------------|
| Participant                  | Completes assessment, controls profile, joins queues, battles, scores, confirms fairness, reports, blocks and exercises data rights. |
| Product owner                | Owns scope, value, prioritisation and release acceptance.                                                                            |
| Android engineering          | Owns mobile architecture, accessibility, media integration, security and release quality.                                            |
| Backend engineering          | Owns APIs, state machines, algorithms, data integrity, security and observability.                                                   |
| SRE / DevOps                 | Owns infrastructure, delivery, SLOs, incident response, capacity, backups and cost.                                                  |
| Content editor               | Creates competitions, questions, localisations, guidance, tags and safety metadata.                                                  |
| Content reviewer             | Approves content through two-person control and validates bilingual equivalence.                                                     |
| Moderator                    | Reviews reports and risk signals, applies actions and records reasoned decisions.                                                    |
| Trust and Safety lead        | Owns community rules, enforcement policy, escalation, abuse models, appeals and safety metrics.                                      |
| Privacy owner / DPO function | Owns processing records, DPIA, retention, rights requests, transfers and breach notification.                                        |
| Security owner               | Owns threat model, ASVS/MASVS mapping, vulnerability management, penetration testing and risk acceptance.                            |
| Data / affinity analyst      | Validates assessment and matching quality using minimised, governed data.                                                            |
| Customer support             | Handles account, technical and non-emergency user issues without access to unnecessary sensitive data.                               |
| Legal counsel                | Approves terms, privacy, consumer, intellectual-property and transfer positions.                                                     |
| Academic assessor            | Evaluates the separate university deliverables and does not certify commercial readiness.                                            |

## 3.1 RACI for launch-critical decisions

| **Decision**               | **Accountable**    | **Responsible**               | **Required consultation**                 |
|----------------------------|--------------------|-------------------------------|-------------------------------------------|
| Commercial scope           | Product owner      | Product and engineering leads | Legal, privacy, safety, operations        |
| Affinity model publication | Product owner      | Data/affinity analyst         | Privacy, safety, independent reviewer     |
| Matching formula change    | Product owner      | Backend and data teams        | Safety, privacy, SRE                      |
| Scoring/strike rule change | Product owner      | Battle domain owner           | Safety, legal, support                    |
| Security risk acceptance   | Security owner     | Engineering owner             | Product, privacy, SRE                     |
| Data transfer approval     | Privacy owner      | Privacy and legal             | Security, procurement, SRE                |
| Production release         | Release manager    | Engineering and SRE           | Product, security, privacy/legal, safety  |
| Emergency feature shutdown | Incident commander | On-call engineering/SRE       | Safety and product as soon as practicable |

## 3.2 Required controlled artefacts

- Knowledge Base and change log.

- Architecture Decision Records.

- Requirement-to-code-to-test traceability matrix.

- Threat model and control mapping.

- Data inventory, processing records, DPIA and transfer assessments.

- Content pack versions and approval records.

- Runbooks, incident plans and disaster-recovery procedures.

- Release evidence pack containing builds, SBOM, tests, scans, approvals and deployment identifiers.

# 4. Legal, policy and regulatory design

| **Legal notice:** This section is an engineering compliance baseline, not a substitute for qualified legal advice. The operating legal entity, launch countries, contracts and final legal bases must be approved by counsel before release. |
|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|

## 4.1 Primary legal baseline

The first-launch baseline assumes the service is offered to individuals in the Kingdom of Saudi Arabia and is therefore designed around the Saudi Personal Data Protection Law, its Implementing Regulations and the Regulation on Personal Data Transfer Outside the Kingdom. The service must also comply with Google Play policies for user-generated content and one-to-one interaction. Additional jurisdictions are disabled until their trigger assessment and legal requirements are approved.

| **Framework**                           | **Applicability**                                                                | **Required engineering response**                                                                                                                                 |
|-----------------------------------------|----------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| Saudi PDPL and Implementing Regulations | Primary launch jurisdiction and processing concerning individuals in the Kingdom | Lawfulness, fairness, purpose limitation, minimisation, transparency, security, rights handling, DPIA, breach response, processing records and transfer controls. |
| Saudi transfer regulation               | Any processing or disclosure outside the Kingdom                                 | Document purpose and legal basis, minimum data, country/provider assessment, safeguards and transfer risk assessment.                                             |
| Google Play UGC policy                  | Live one-to-one user speech and user identity/content                            | Terms acceptance, clear prohibited conduct, ongoing moderation, in-app reporting, user blocking, adult screening and accurate content rating.                     |
| OWASP ASVS/MASVS and NIST SSDF          | Contractual and engineering assurance baseline, not law                          | Translate controls into implementation, tests and evidence.                                                                                                       |
| GDPR or other foreign law               | Only when offered to or monitoring individuals in a triggering jurisdiction      | Complete a jurisdiction-specific assessment before availability.                                                                                                  |

## 4.2 Controller and processor roles

- The Minduel Operating Entity is the controller for account, profile, assessment, matching, battle, safety, support and analytics processing.

- Cloud, notification, identity, security-monitoring and support vendors are processors or subprocessors unless a legal assessment determines another role.

- Every processor agreement must define purpose, categories, duration, security, breach notification, subprocessors, deletion/return and audit cooperation.

- The public app must disclose the controller’s legal name, address, contact channel and privacy contact before launch.

## 4.3 Processing-purpose and legal-basis register

| **Processing activity** | **Data**                                                           | **Purpose**                                | **Default legal treatment**                                               | **User control**                                  |
|-------------------------|--------------------------------------------------------------------|--------------------------------------------|---------------------------------------------------------------------------|---------------------------------------------------|
| Account authentication  | Provider subject ID, email where supplied, session/device metadata | Create and secure the account              | Contract/service necessity; security interests; counsel approval required | Account deletion and session management           |
| Adult eligibility       | Age confirmation and, only if required, verification result        | Prevent minors entering stranger audio     | Legal/policy compliance and safety                                        | Required for live use; minimise evidence retained |
| Public identity         | Alias and curated avatar                                           | Display and accountability                 | Contract/service delivery                                                 | Editable subject to policy                        |
| Optional profile        | Country band, education, interests, self-description               | Personalisation and display                | Consent or requested service configuration                                | Per-field visibility and matching-use controls    |
| Assessment responses    | 100 binary answers and timing/quality signals                      | Generate Affinity Vector                   | Explicit informed consent for profiling is the default engineering rule   | Pause, retake, withdraw and delete                |
| Affinity Vector         | 32 values, confidence, versions                                    | Matching and recommendation                | Explicit informed consent; no high-impact external decisions              | Matching-use toggle and deletion                  |
| Live audio              | Ephemeral encrypted media packets                                  | Real-time conversation                     | User-requested service performance                                        | Mute, leave; no default recording                 |
| Peer scores and strikes | Scores, fairness responses, totals and versions                    | Game result, integrity and abuse detection | Contract and legitimate service-integrity interests                       | History access and deletion/anonymisation policy  |
| Safety reports          | Reason, notes, battle context, action history                      | Moderation, safety and legal claims        | Legitimate safety and legal interests                                     | Reporter can submit; access restricted            |
| Essential telemetry     | Device/app version, errors, latency, security events               | Reliability, security and fraud prevention | Service necessity and legitimate security interests                       | Minimised; no advertising use                     |
| Optional analytics      | Product events not required for operation                          | Product improvement and experiments        | Consent where required                                                    | Opt-in/withdrawal                                 |
| Direct marketing        | Push/email campaign preferences                                    | Marketing                                  | Prior consent where required                                              | Separate opt-in and unsubscribe                   |

## 4.4 Data-subject rights

| **Right / request**     | **System capability**                                                                                           | **Operational control**                                |
|-------------------------|-----------------------------------------------------------------------------------------------------------------|--------------------------------------------------------|
| Notice and transparency | English and Arabic privacy notice, just-in-time notices and purpose explanations                                | Versioned publication and acceptance records           |
| Access / export         | Machine-readable account, profile, assessment, vector, battle and moderation data that may legally be disclosed | Identity verification, scoped export and audit trail   |
| Correction              | Editable profile and support-assisted correction for protected records                                          | Notify downstream processors where required            |
| Consent withdrawal      | Disable optional analytics or withdraw affinity profiling/matching; stop future processing that relies on consent | Withdrawal does not invalidate prior lawful processing; withdrawing a required affinity consent disables the core experience until renewed |
| Deletion                | Orchestrated deletion/anonymisation across databases, caches, indexes, vendors and backups through expiry       | Safety/legal holds require documented scope and review |
| Complaint               | Privacy contact and internal escalation                                                                         | Track response and regulator escalation paths          |

## 4.5 Breach response obligations

- The controller must maintain tested procedures for detecting, triaging, containing and documenting personal-data breaches.

- When a breach may harm personal data, data subjects, rights or interests, the competent Saudi authority must be notified within the applicable 72-hour period after awareness, with supplementary information provided as soon as possible when initially incomplete.

- Affected individuals must be notified without undue delay where the incident may harm their data or conflict with their rights or interests.

- Processor contracts must require immediate notice to Minduel, with an internal target of no more than 12 hours after processor awareness.

- All decisions, notifications, corrective actions and evidence must be retained in the incident record.

## 4.6 Google Play and UGC obligations

- Terms and community rules must be accepted before a participant enters live interaction.

- Objectionable content and conduct must be clearly defined and prohibited.

- Report and block must be available in-app for one-to-one interaction.

- Moderation must be ongoing and proportionate to private live voice risk.

- Children must be excluded through an appropriate age screen and applicable-law controls.

- Store content rating, Data Safety declarations and privacy disclosures must accurately describe live UGC and collected data.

## 4.7 Commercial and intellectual-property requirements

- Subscription, pricing, refund and cancellation rules must comply with applicable consumer and Google Play billing requirements before monetisation.

- Competition and question text must have documented ownership or licence; public-domain sources must be recorded and adaptations must be reviewed.

- Arabic and English translations, illustrations, fonts, icons and audio assets require commercial-use rights.

- The service must publish acceptable-use, moderation, appeal, termination and intellectual-property complaint procedures.

- No legal or marketing material may call the Affinity Vector scientifically complete, clinical or diagnostic.

# 5. Privacy architecture and data lifecycle

## 5.1 Privacy principles

| **ID**   | **Principle**               | **Requirement**                                                                                           |
|----------|-----------------------------|-----------------------------------------------------------------------------------------------------------|
| PRIV-001 | Lawfulness and transparency | Every data element has an approved purpose, legal treatment and user-facing explanation.                  |
| PRIV-002 | Purpose limitation          | Data collected for matching or safety is not repurposed for advertising or employment decisions.          |
| PRIV-003 | Data minimisation           | Collect the minimum necessary; no exact location, call recording or arbitrary demographic collection.     |
| PRIV-004 | Accuracy                    | Participants can correct profile data; vector versions and quality flags prevent stale or misleading use. |
| PRIV-005 | Storage limitation          | Retention periods are automated and exceptions require documented legal hold.                             |
| PRIV-006 | Security                    | Encryption, access control, audit and incident response protect data through its lifecycle.               |
| PRIV-007 | Accountability              | Processing records, DPIA, transfer assessments, tests and approvals are maintained.                       |
| PRIV-008 | Privacy by default          | Optional fields are private and excluded from matching until explicitly enabled.                          |
| PRIV-009 | No hidden recording         | Raw calls and answer segments are not recorded or uploaded for scoring.                                   |
| PRIV-010 | Separation                  | Private identity, public profile, vectors, moderation and analytics use separate access domains.          |

## 5.2 Data classification

| **Class**                      | **Examples**                                               | **Default protection**                                                                    |
|--------------------------------|------------------------------------------------------------|-------------------------------------------------------------------------------------------|
| Public pseudonymous            | Alias, curated avatar, deliberately shared profile fields  | Visible only within intended app contexts; still protected from scraping and bulk export. |
| Internal personal              | Account/provider IDs, email, device sessions, country band | Encrypted, least privilege, no opponent access.                                           |
| Derived sensitive-like profile | Affinity Vector, assessment quality, content boundaries    | Restricted access, explicit matching permission, excluded from logs and notifications.    |
| Safety restricted              | Reports, enforcement, linked-account risk signals          | Need-to-know moderator access, audited reads and writes.                                  |
| Security restricted            | Refresh tokens, keys, secrets, incident evidence           | Secret manager or hardened security store; never exposed to ordinary staff.               |
| Operational minimised          | Correlation IDs, latency, app version, error code          | Short retention, redaction and aggregation.                                               |

## 5.3 Normative retention schedule

| **Data category**                     | **Retention**                                                                                   | **Deletion / exception rule**                                                                                     |
|---------------------------------------|-------------------------------------------------------------------------------------------------|-------------------------------------------------------------------------------------------------------------------|
| Account identity and profile          | Until deletion or account closure; soft-delete recovery window 30 days                          | Hard delete or irreversible anonymisation after window unless legal hold applies.                                 |
| Consent and policy acceptance         | Active processing period plus 5 years                                                           | Required to demonstrate compliance and historical terms.                                                          |
| Raw assessment responses              | 90 days after vector creation by default                                                        | Earlier deletion on account deletion; longer research retention requires separate consent and dataset governance. |
| Affinity Vector                       | Until superseded, matching withdrawal or account deletion; superseded vector metadata 24 months | Historical battles retain only the vector version identifier, not another user’s values.                          |
| Queue and presence                    | Seconds to hours                                                                                | Redis TTL; durable audit limited to reservation/result metadata.                                                  |
| Battle summary and round scores       | 24 months                                                                                       | Participant history may show a shorter user-facing period; records are minimised or anonymised after deletion.    |
| Fairness responses and strike totals  | 12 months                                                                                       | Longer retention only for linked safety investigation.                                                            |
| Reports and ordinary moderation cases | 24 months after closure                                                                         | Severe threats, bans or legal claims may be retained up to 5 years with periodic review.                          |
| Blocks                                | Until user removes the block or either account is deleted                                       | Pair exclusion may remain as irreversible pseudonymous safety hash where legally justified.                       |
| Access and administrative audit logs  | 5 years for processing records and privileged activity where applicable                         | Tamper-evident storage and restricted access.                                                                     |
| Application logs                      | 30 days hot plus up to 90 days archive                                                          | No tokens, vectors, report notes or private profile values.                                                       |
| Security events                       | 12 months; critical incidents 5 years                                                           | Subject to minimisation and access controls.                                                                      |
| Push tokens                           | Until invalid, logout, revocation or account deletion                                           | Delete promptly after provider invalidation.                                                                      |
| Backups                               | 35-day rolling encrypted retention                                                              | Deletion propagates through normal backup expiry; restore procedures reapply deletion tombstones.                 |

## 5.4 Data deletion workflow

> 1\. Reauthenticate the requester for a high-risk deletion operation.
>
> 2\. Create an auditable deletion request and immediately disable new queue entry.
>
> 3\. Terminate active sessions and safely end or detach active battles.
>
> 4\. Delete or anonymise profile, assessment, vector, device, notification and optional analytics data.
>
> 5\. Remove Redis queue, presence, rate-limit and cached records associated with the account where technically appropriate.
>
> 6\. Disassociate or anonymise battle integrity records while preserving result consistency and opponent history.
>
> 7\. Propagate deletion to processors and record confirmations.
>
> 8\. Maintain a deletion tombstone only where required to prevent restoration from backup or enforce a lawful ban.
>
> 9\. Complete backup expiry and verify that a restore process replays deletion tombstones.
>
> 10\. Notify the user when the operation is complete or explain any lawful retained scope.

## 5.5 Cross-border and vendor processing

- Saudi-region processing is the default.

- Any provider outside the Kingdom requires a documented transfer purpose, legal basis, minimum-data assessment, destination evaluation and appropriate safeguard.

- The controller must maintain current subprocessors, locations and contract terms.

- Sensitive-like derived profiles and safety data must not leave the approved region unless explicitly risk-assessed and approved.

- Vendor access is time-limited, least privilege, logged and reviewed.

# 6. Functional requirements

| **ID** | **Capability**             | **Acceptance summary**                                                                                                             |
|--------|----------------------------|------------------------------------------------------------------------------------------------------------------------------------|
| FR-001 | Language selection         | The user can select English or Arabic before authentication; all unauthenticated UI updates immediately and Arabic uses RTL.       |
| FR-002 | Authentication             | The user can create or access an account through approved Credential Manager flows; the backend validates provider assertions.     |
| FR-003 | Age and policies           | The user must pass the adult gate and accept current Terms, Privacy Notice, Community Rules, Affinity Profiling and Affinity Matching before continuing to the core experience. |
| FR-004 | Alias and avatar           | The user can create a policy-compliant alias and select a curated avatar.                                                          |
| FR-005 | Profile controls           | The user can edit optional profile fields and independently control visibility; withdrawing required matching use disables the core experience until renewed. |
| FR-006 | Assessment resume          | The user can start, pause, resume and review the 100-item assessment.                                                              |
| FR-007 | Vector generation          | A completed valid assessment produces a versioned 32-dimensional vector and confidence values.                                     |
| FR-008 | Assessment summary         | The user sees a non-diagnostic summary, quality notice and matching-use control.                                                   |
| FR-009 | Canvas discovery           | The home screen provides a semantic-zoom competition canvas.                                                                       |
| FR-010 | Accessible discovery       | Search, filters and an accessible list are equivalent first-class discovery paths.                                                 |
| FR-011 | Competition detail         | The user can view description, examples, difficulty, duration, activity and content warnings.                                      |
| FR-012 | Competition queue          | The user can join or cancel a language-and-competition queue.                                                                      |
| FR-013 | Random queue               | The user can join or cancel random affinity matching.                                                                              |
| FR-014 | Atomic matching            | The server pairs two eligible participants atomically and prevents double reservation.                                             |
| FR-015 | Match acceptance           | Both users receive a short acceptance window before battle connection.                                                             |
| FR-016 | Audio connection           | Encrypted audio connects after an accepted match; route, mute and connection quality are visible.                                  |
| FR-017 | Competition recommendation | A random match receives four safe, diverse, pair-aligned competition options when available.                                       |
| FR-018 | Competition agreement      | Both participants vote; battle begins only after a common selection or approved neutral fallback.                                  |
| FR-019 | Question selection         | The server selects ten versioned, eligible, non-repeating and pair-aligned questions.                                              |
| FR-020 | Turn order                 | Seat A answers first in odd rounds and Seat B first in even rounds.                                                                |
| FR-021 | Answer completion          | The active speaker can mark an answer started and completed; live audio is not uploaded for scoring.                               |
| FR-022 | Peer score                 | The listening participant submits one integer score from 0 to 10 for the opponent answer.                                          |
| FR-023 | Score concealment          | Neither participant sees the received score until both round scores are locked.                                                    |
| FR-024 | Score reveal               | Both received scores are revealed simultaneously.                                                                                  |
| FR-025 | Fairness response          | Each participant answers Fair or Unfair for the score received.                                                                    |
| FR-026 | Strike generation          | An explicit Unfair response creates one concealed strike against the scorer.                                                       |
| FR-027 | Discussion                 | After fairness response or timeout, participants can enter unscored discussion.                                                    |
| FR-028 | Readiness                  | Both participants indicate readiness before normal round advancement.                                                              |
| FR-029 | Reconnection               | A reconnecting client restores authoritative state from sequence and snapshot.                                                     |
| FR-030 | Three-strike penalty       | At result calculation, three or more strikes cause one 10-point deduction.                                                         |
| FR-031 | Five-strike loss           | Five or more strikes cause automatic loss regardless of score, but do not end the ten-round battle.                                |
| FR-032 | Double disqualification    | If both receive at least five strikes, neither wins.                                                                               |
| FR-033 | Result                     | The result page shows both aliases, raw scores, strike totals, penalties, adjusted scores, status and outcome.                     |
| FR-034 | Strike timing              | No current strike count or automatic-loss status is shown before the final result.                                                 |
| FR-035 | Experience                 | The winner receives adjusted score × 0.01 exactly once; loser, tie and double disqualification receive zero.                       |
| FR-036 | Title                      | The user’s title is derived from total experience and updates at each 100-point boundary.                                          |
| FR-037 | History                    | The user can view minimised battle history without audio or private opponent data.                                                 |
| FR-038 | Mute                       | Mute is available throughout live interaction.                                                                                     |
| FR-039 | Leave                      | The user can leave safely without negotiating with the opponent.                                                                   |
| FR-040 | Report                     | The user can report during or after a battle with reason and optional notes.                                                       |
| FR-041 | Block                      | The user can block immediately; future matching is prevented.                                                                      |
| FR-042 | Notifications              | The system sends match, account, moderation and operational notifications without sensitive data.                                  |
| FR-043 | Session management         | The user can review and terminate active sessions.                                                                                 |
| FR-044 | Privacy controls           | The user can view processing explanations, withdraw optional consent and request export or deletion.                               |
| FR-045 | Content administration     | Authorised staff can create, localise, review, approve, suspend and retire competitions and questions.                             |
| FR-046 | Moderation administration  | Moderators can review reports, risk signals, actions and appeals under RBAC.                                                       |
| FR-047 | Feature controls           | Authorised operators can disable random matching, competition queues, audio, scoring, progression or content safely.               |
| FR-048 | Audit                      | Privileged actions and material algorithm/configuration changes are auditable.                                                     |
| FR-049 | Support                    | Support staff can resolve account and technical issues without access to unnecessary vectors or safety notes.                      |
| FR-050 | Data export                | A verified user can obtain a structured export within the operational legal deadline.                                              |
| FR-051 | Account deletion           | A verified user can initiate deletion and receive completion status.                                                               |
| FR-052 | Minimum version            | The app can enforce a minimum supported client protocol and safe upgrade path.                                                     |
| FR-053 | Maintenance                | Operators can place services into maintenance or partial-degraded mode with clear user messaging.                                  |
| FR-054 | Rate-limit feedback        | Clients receive safe, localised cooldown errors without disclosure of anti-abuse thresholds.                                       |
| FR-055 | Appeal                     | A sanctioned user can submit an appeal when policy allows.                                                                         |
| FR-056 | Content boundaries         | The user can configure supported content exclusions used as hard filters.                                                          |
| FR-057 | Accessibility settings     | The user can reduce motion, use scalable text and access logical TalkBack navigation.                                              |
| FR-058 | RTL                        | All critical flows render and operate correctly in Arabic RTL.                                                                     |
| FR-059 | Operational status         | The client presents connection, queue, maintenance and recovery states accurately.                                                 |
| FR-060 | No hidden AI score         | The product must not represent or perform automated answer scoring without a separately approved future version and policy change. |

# 7. Core business rules

| **ID** | **Rule**                    | **Normative requirement**                                                                                                                    |
|--------|-----------------------------|----------------------------------------------------------------------------------------------------------------------------------------------|
| BR-001 | One live context            | A user may have at most one active queue membership, one reservation and one active battle.                                                  |
| BR-002 | Language isolation          | The server rejects queue, match, battle or content language mismatch.                                                                        |
| BR-003 | Adult eligibility           | A user without valid adult eligibility cannot enter a live queue.                                                                            |
| BR-004 | Assessment readiness        | Random matching requires a complete, non-superseded vector that passes minimum quality checks.                                               |
| BR-005 | Block exclusion             | Blocked pairs are never eligible for discovery, recommendation, queue pairing or rematch.                                                    |
| BR-006 | Severe safety exclusion     | Pairs subject to approved severe-report exclusion are never matched.                                                                         |
| BR-007 | Private vector              | No opponent, ordinary support user or client payload receives another participant’s vector.                                                  |
| BR-008 | Profile separation          | Visibility does not imply matching permission and matching permission does not imply visibility.                                             |
| BR-009 | Protected attributes        | Gender, precise age, disability, religion, ethnicity, health and exact location are not similarity weights.                                  |
| BR-010 | Competition queue           | Competition-mode matching pairs only users waiting for the same active competition version and language.                                     |
| BR-011 | Four options                | Random mode returns four safe recommendations when at least four exist; otherwise it returns safe available options plus a neutral fallback. |
| BR-012 | Ten rounds                  | A normal battle contains exactly ten rounds and records termination reason if incomplete.                                                    |
| BR-013 | Content eligibility         | A question is served only when language, version, safety review, scoring guidance and lifecycle state are valid.                             |
| BR-014 | No repeat                   | A battle cannot contain the same question version twice.                                                                                     |
| BR-015 | Recent exposure             | Recently seen questions are excluded when sufficient alternatives exist.                                                                     |
| BR-016 | Turn fairness               | First speaker alternates by round.                                                                                                           |
| BR-017 | One peer score              | Each participant may submit exactly one score for the opponent per round.                                                                    |
| BR-018 | Score range                 | Peer scores are integers in the inclusive range 0 to 10.                                                                                     |
| BR-019 | Concealment                 | Both scores remain concealed until both are locked.                                                                                          |
| BR-020 | One fairness response       | Each received score supports exactly one final Fair or Unfair decision.                                                                      |
| BR-021 | Timeout fairness            | A fairness-response timeout creates no strike.                                                                                               |
| BR-022 | Strike target               | An Unfair response creates one strike against the participant who assigned the disputed score.                                               |
| BR-023 | Disputed score              | A disputed score remains in the raw competition total.                                                                                       |
| BR-024 | Hidden strikes              | Current strike totals and automatic-loss status are not sent to clients before result finalisation.                                          |
| BR-025 | Penalty                     | Three or more strikes cause one 10-point penalty; there is no second penalty because five strikes already cause automatic loss.              |
| BR-026 | Automatic loss              | Five or more strikes override numeric score comparison.                                                                                      |
| BR-027 | Continue after fifth strike | The battle continues through remaining rounds unless safety, disconnect or abandonment rules terminate it.                                   |
| BR-028 | Double disqualification     | Both participants reaching five strikes produces double disqualification.                                                                    |
| BR-029 | Tie                         | Equal adjusted scores produce a tie only when neither participant is automatically disqualified.                                             |
| BR-030 | No arbitrary tie-break      | The system does not invent a winner for equal adjusted totals.                                                                               |
| BR-031 | Winner experience           | Experience gain equals winner adjusted score × 0.01.                                                                                         |
| BR-032 | No non-winner experience    | Losers, ties, double disqualifications, cancellations and forfeits receive zero experience.                                                  |
| BR-033 | Experience cap              | Total experience is clamped to 1000.00.                                                                                                      |
| BR-034 | Atomic progression          | Result finalisation and experience award are one idempotent transaction.                                                                     |
| BR-035 | Title derivation            | Title index is min(floor(totalExperience/100),9).                                                                                            |
| BR-036 | Discussion unscored         | Discussion content never changes submitted scores or fairness decisions.                                                                     |
| BR-037 | No recording                | Raw calls and discussion are not recorded.                                                                                                   |
| BR-038 | Microphone consent          | The microphone activates only after clear user action and visible in-call state.                                                             |
| BR-039 | Safety exit                 | Leaving for safety never requires opponent agreement.                                                                                        |
| BR-040 | Report after leave          | A report can be submitted after leaving or after a terminated battle.                                                                        |
| BR-041 | Block effect                | A block takes effect immediately for future discovery and matching.                                                                          |
| BR-042 | Reconnection                | A reconnecting client receives authoritative snapshot and events after its last acknowledged sequence.                                       |
| BR-043 | Forfeit experience          | A win by disconnect or protocol forfeit awards no experience in Version 1 to prevent farming.                                                |
| BR-044 | Answer timeout              | An unanswered turn receives a server-recorded no-answer score of 0; the opponent still completes the round.                                  |
| BR-045 | Score timeout               | Failure to submit a peer score transitions to unresponsive handling and may cause forfeit; the server does not fabricate a peer score.       |
| BR-046 | Readiness timeout           | A readiness timeout triggers reminders and unresponsive handling, not a strike.                                                              |
| BR-047 | Idempotency                 | Duplicate commands return the previously accepted result and cannot duplicate side effects.                                                  |
| BR-048 | Content versioning          | Material content or rule changes create new versions; historical records keep the version used.                                              |
| BR-049 | Question seed               | Question selection is reproducible from a protected server seed and unpredictable to clients.                                                |
| BR-050 | No high-impact use          | Affinity, peer scores and strikes are not used for employment, education, credit, insurance, healthcare, legal or governmental decisions.    |
| BR-051 | No sensitive notifications  | Notifications contain no vectors, private profile data, report notes, strike totals or opponent identity beyond safe alias context.          |
| BR-052 | Banned session invalidation | Deleted, suspended or banned accounts cannot re-enter through cached or active tokens.                                                       |
| BR-053 | Content approval            | The same staff account cannot both author and finally approve production content.                                                            |
| BR-054 | Kill switches               | Safety and operational kill switches override normal product availability.                                                                   |
| BR-055 | No public raw metrics       | Queue sizes and relevance indicators shown to users are bucketed and cannot reveal individual presence.                                      |
| BR-056 | No hidden trait explanation | Explanations never disclose or imply another user’s private attribute or mental state.                                                       |
| BR-057 | No score editing            | A submitted peer score cannot be edited, withdrawn or replaced.                                                                              |
| BR-058 | No fairness editing         | A submitted fairness response cannot be edited.                                                                                              |
| BR-059 | Result immutability         | Finalised results are immutable except through a versioned administrative correction process with full audit.                                |
| BR-060 | Legal holds                 | Legal or safety holds are scoped, approved, time-limited and reviewed; they do not justify unlimited retention.                              |

# 8. User journeys, screen catalogue and visual-system requirements

## 8.1 First-run journey

> 1\. Splash restores session, checks maintenance and verifies minimum supported client protocol.
>
> 2\. Language selection immediately switches copy and direction.
>
> 3\. Onboarding explains pseudonymity, adult-only live voice, peer scoring, hidden strikes and safety controls.
>
> 4\. Terms, privacy, community rules and age gate are accepted and versioned.
>
> 5\. Credential Manager authenticates through passkey, Google or approved fallback.
>
> 6\. The user creates an alias and chooses a curated avatar.
>
> 7\. Assessment introduction explains purpose, duration, non-diagnostic nature, pause/resume and matching-use consent.
>
> 8\. The user completes 100 binary items with autosave and reversible navigation before final submission.
>
> 9\. The app presents a broad affinity summary, confidence/quality explanation and retake policy.
>
> 10\. Home exposes canvas discovery, list/search, random match, profile, history and privacy settings.

## 8.2 Random-match journey

> 1\. The participant confirms language, microphone readiness and content boundaries.
>
> 2\. The server validates account, vector, block graph, protocol and queue eligibility.
>
> 3\. The participant enters the language-specific random queue.
>
> 4\. Candidate retrieval, exact ranking and atomic reservation select an eligible partner.
>
> 5\. Both participants receive a limited match-acceptance window.
>
> 6\. After both accept, audio connects and the server recommends four competitions.
>
> 7\. Participants may discuss and vote; a common selection starts the battle.
>
> 8\. If no agreement is reached, a safe second set or neutral random fallback may be used; either participant may leave.

## 8.3 Competition-canvas journey

> 1\. The participant explores category clusters through semantic zoom or accessible list/search.
>
> 2\. Competition details show description, difficulty, duration, content warnings and approximate activity.
>
> 3\. Join enters the exact language-and-competition-version queue.
>
> 4\. An atomic exact match is reserved and accepted.
>
> 5\. Audio connects and the battle starts directly because the competition is already fixed.

## 8.4 Round journey

> 1\. The same question and scoring guidance appear to both users.
>
> 2\. The assigned first speaker answers while the listener sees a listening state.
>
> 3\. The listener submits a concealed integer peer score.
>
> 4\. The second speaker answers without seeing the first received score.
>
> 5\. The first speaker submits the second concealed peer score.
>
> 6\. The server locks both scores and reveals each participant’s received score simultaneously.
>
> 7\. Each participant selects Fair or Unfair; any resulting strike is stored but not disclosed.
>
> 8\. The discussion phase begins and remains unscored.
>
> 9\. Both participants press Ready; the server advances or applies timeout/unresponsive rules.

## 8.5 Screen catalogue

| **ID** | **Screen**                             | **Primary responsibility**                                                   |
|--------|----------------------------------------|------------------------------------------------------------------------------|
| S-01   | Splash / maintenance / required update | Session restoration, protocol compatibility and safe routing.                |
| S-02   | Language                               | English/Arabic selection and RTL preview.                                    |
| S-03   | Onboarding and safety                  | Value, pseudonymity, adult gate, peer scoring, hidden strikes and controls.  |
| S-04   | Authentication                         | Credential Manager flows, email-link fallback and recovery.                  |
| S-05   | Terms and consent                      | Versioned mandatory acceptance and granular optional consent.                |
| S-06   | Alias and avatar                       | Policy-compliant public identity.                                            |
| S-07   | Assessment introduction                | Purpose, time, privacy, pause and non-diagnostic disclaimer.                 |
| S-08   | Assessment item                        | Binary choice, progress, back and autosave.                                  |
| S-09   | Assessment result                      | Affinity summary, confidence, retake and matching use.                       |
| S-10   | Home canvas                            | Semantic-zoom discovery.                                                     |
| S-11   | Home list/search                       | Accessible categories, search and filters.                                   |
| S-12   | Competition detail                     | Description, warnings, duration, examples and join.                          |
| S-13   | Competition waiting                    | Elapsed time, cancel, status and safe background notification.               |
| S-14   | Random match setup                     | Language, boundaries, microphone and queue action.                           |
| S-15   | Match found / acceptance               | Safe alias preview if permitted, countdown and acceptance.                   |
| S-16   | Connection progress                    | WebSocket and WebRTC connection state, route and retry.                      |
| S-17   | Competition negotiation                | Four options, discussion and private vote state.                             |
| S-18   | Battle round                           | Question, turn, peer score, reveal, fairness, discussion and readiness.      |
| S-19   | Connection recovery                    | Grace countdown, replay status and safe exit.                                |
| S-20   | Battle result                          | Both raw scores, strikes, penalties, adjusted scores, result and experience. |
| S-21   | Profile                                | Alias, avatar, optional fields, visibility and matching use.                 |
| S-22   | History                                | Minimised sessions and results without audio.                                |
| S-23   | Report and block                       | Reason, optional notes, immediate block and confirmation.                    |
| S-24   | Privacy and data                       | Processing explanation, export, withdrawal and deletion.                     |
| S-25   | Session security                       | Active devices, session termination and recent security events.              |
| S-26   | Settings                               | Language, notifications, accessibility, audio and account.                   |
| S-27   | Appeal                                 | Eligible moderation appeal and status.                                       |

## 8.6 Visual design system requirements

| **Area**      | **Normative requirement**                                                                                                            |
|---------------|--------------------------------------------------------------------------------------------------------------------------------------|
| Design tokens | All colours, typography, spacing, radii, elevation, motion and state treatments are tokenised and shared across English and Arabic.  |
| Touch targets | Interactive targets are at least 48 dp and remain usable with font/display scaling.                                                  |
| Colour        | No information is encoded by colour alone; contrast targets align with WCAG 2.2 AA intent.                                           |
| Typography    | Licensed English and Arabic families must support the complete character sets and readable numerals.                                 |
| RTL           | Navigation order, directional icons, alignment and gestures mirror correctly; media and score semantics remain logically consistent. |
| Battle safety | Mute, leave, report and block remain reachable in one or two actions throughout live use.                                            |
| Scoring UX    | The 0–10 selector is clear, one-time and locked after submission; the received score is not shown until both scores are locked.      |
| Fairness UX   | Fair and Unfair are presented neutrally; Unfair must not be visually rewarded or framed as retaliation.                              |
| Strike UX     | No strike count, warning or auto-loss status appears during battle. Both totals appear only at result.                               |
| Result UX     | Raw score, strike count, penalty, adjusted score, result and experience are visually separated.                                      |
| Canvas        | Only visible nodes are composed and hit-tested; stable positioning, search and list mode are mandatory.                              |
| Motion        | Reduced-motion setting disables non-essential zoom and reveal animation without hiding state changes.                                |
| TalkBack      | Canvas has a logical list alternative; live controls have meaningful labels and predictable focus order.                             |
| Errors        | Loading, offline, permission, cooldown, reconnect, maintenance and unsupported-version states are designed, localised and tested.    |

## 8.7 Production and academic Android navigation

The production flavour uses a single Activity because current Android guidance strongly recommends a single-activity Compose application. To satisfy the IU task without compromising the commercial architecture, an academic build flavour may expose LauncherActivity, AuthActivity, AssessmentActivity, MainActivity and BattleActivity as coarse wrappers around the same shared ViewModels, use cases and navigation destinations. Business rules and state remain in shared modules; the academic wrappers contain no domain logic.

# 9. Non-functional requirements and service objectives

| **ID**  | **Quality attribute**      | **Target**                                                                                                                               |
|---------|----------------------------|------------------------------------------------------------------------------------------------------------------------------------------|
| NFR-001 | Audio latency              | Primary-region one-way conversational latency p95 \<250 ms and p99 \<400 ms on supported networks.                                       |
| NFR-002 | Audio join                 | Accepted match to usable audio p95 \<3 seconds and p99 \<5 seconds, excluding denied permission.                                         |
| NFR-003 | Control latency            | Server-to-client battle control event p95 \<300 ms and p99 \<700 ms in-region.                                                           |
| NFR-004 | API read latency           | Ordinary authenticated reads p95 \<300 ms and p99 \<800 ms under launch load.                                                            |
| NFR-005 | API write latency          | Ordinary writes p95 \<500 ms and p99 \<1000 ms excluding external identity/provider latency.                                             |
| NFR-006 | Peer-score acknowledgement | Valid score/fairness command acknowledgement p95 \<300 ms in-region.                                                                     |
| NFR-007 | Match processing           | Candidate processing after eligible-set availability p95 \<500 ms and p99 \<1 second.                                                    |
| NFR-008 | Availability               | Application APIs target 99.9% monthly availability; media target is at least 99.9% or provider contract.                                 |
| NFR-009 | Consistency                | No battle advances twice, diverges in round number, reveals one score early or awards experience twice.                                  |
| NFR-010 | Recovery                   | A reconnecting client restores authoritative state within 5 seconds after connectivity returns under normal load.                        |
| NFR-011 | Data durability            | Finalised results, moderation actions and consent records meet database durability and backup requirements.                              |
| NFR-012 | Privacy                    | No raw call recording; no tokens, private vectors, report notes or sensitive profile values in ordinary logs.                            |
| NFR-013 | Security                   | Backend verifies OWASP ASVS 5.0.0 Level 2 plus selected Level 3 controls; Android verifies MASVS control groups and MASTG evidence.      |
| NFR-014 | Scalability                | API, matching and media scale independently; queue partitioning does not violate language or safety boundaries.                          |
| NFR-015 | Maintainability            | Domain boundaries are architecture-tested; critical algorithms are deterministic and versioned.                                          |
| NFR-016 | Observability              | Every request, match and battle has correlation identifiers, redacted logs, metrics and traces.                                          |
| NFR-017 | Accessibility              | Critical journeys meet WCAG 2.2 AA intent and Android accessibility checks.                                                              |
| NFR-018 | Localisation               | No hard-coded user text; English and Arabic content and layout pass automated and human review.                                          |
| NFR-019 | Battery                    | No polling queue loop; audio and wake resources release immediately after exit.                                                          |
| NFR-020 | Compatibility              | Support a documented Android API range and representative low-, mid- and high-tier devices.                                              |
| NFR-021 | Auditability               | Content, vector, algorithm, score, strike and progression versions are retained with material results.                                   |
| NFR-022 | Cost                       | Per-battle media, compute, storage, notification, support and moderation cost is measured; safety is never disabled solely to meet cost. |
| NFR-023 | Data rights                | Verified export and deletion complete within the legally approved operational deadline.                                                  |
| NFR-024 | DDoS resilience            | The platform withstands the approved load and abuse envelope without violating data integrity or safety controls.                        |
| NFR-025 | Rate-limit consistency     | Rate limits work across horizontally scaled instances and fail safely if the limiter is impaired.                                        |
| NFR-026 | Input validation           | Every external field has type, size, normalisation, allow-list/range and rejection-code rules.                                           |
| NFR-027 | Release reproducibility    | Every release is built from a tagged commit with locked dependencies, SBOM, signed artefacts and retained evidence.                      |
| NFR-028 | Backup                     | Encrypted backups complete on schedule and restoration is exercised at least quarterly.                                                  |
| NFR-029 | RPO                        | Production database recovery point objective is 15 minutes or better.                                                                    |
| NFR-030 | RTO                        | Critical application recovery time objective is 2 hours; media recovery target is 30 minutes.                                            |
| NFR-031 | Moderation capacity        | Report backlog and severe-case response remain within approved safety SLAs.                                                              |
| NFR-032 | Supportability             | Operational runbooks exist for every critical alert and are exercised.                                                                   |
| NFR-033 | Test reliability           | Critical CI tests have \<0.5% flaky-run rate and no quarantined release-gate tests.                                                      |
| NFR-034 | Code quality               | No unresolved critical/high static-analysis issue; critical domain modules meet approved coverage and mutation thresholds.               |
| NFR-035 | Secure updates             | Unsupported app versions are blocked or degraded safely; update prompts do not strand users in active battles.                           |
| NFR-036 | Time correctness           | Server time is authoritative; timestamps use UTC internally and locale-aware display.                                                    |
| NFR-037 | Data minimisation          | Telemetry cardinality and payloads are bounded; no high-cardinality private values become metric labels.                                 |
| NFR-038 | Graceful degradation       | Provider or component failure produces explicit safe states rather than fabricated scores or partial results.                            |
| NFR-039 | Capacity headroom          | Steady-state production runs below 70% of critical CPU, memory, connection and database saturation limits.                               |
| NFR-040 | Policy currency            | Legal and app-store policy requirements are reviewed before every major release and at least quarterly.                                  |

# 10. Affinity assessment and vector model

**Owner amendment — 11 September 2026:** [ADR-0042](../adr/ADR-0042-incremental-acp2-assessment.md)
supersedes conflicting older ACP-1 content and game-entry requirements below.
The supplied ACP-2 v0.2 contains 128 questions across 32 dimensions. Users answer
eight questions before each of their first sixteen games; a completed game
unlocks the next section. Answers persist and resume on the server. Only the
completed 128-answer profile is used by affinity-dependent features. Before
completion, users who finished their current section may play without partial
affinity scoring. Owner activation does not establish independent production
validation. See [the implementation contract](../engineering/incremental-assessment.md)
for source content, artwork, scoring, language handling and persistence rules.

## 10.1 Scientific and product boundary

The assessment is a self-report product instrument designed to estimate conversational compatibility. One hundred binary responses cannot completely evaluate a person, culture, knowledge, values or personality. The output is therefore called an Affinity Vector and must be validated against the product purpose: safer and more enjoyable conversations. It must not be represented as a clinical or universally valid personality result.

## 10.2 Version 1 dimensions

| **\#** | **Dimension**          | **Group**          | **Meaning**                                                       |
|--------|------------------------|--------------------|-------------------------------------------------------------------|
| 1      | Openness / intellect   | Big Five-style     | Curiosity, imagination and preference for novel or complex ideas. |
| 2      | Conscientiousness      | Big Five-style     | Preference for planning, consistency and follow-through.          |
| 3      | Extraversion           | Big Five-style     | Social energy and preference for outward engagement.              |
| 4      | Agreeableness          | Big Five-style     | Cooperative, considerate and harmony-oriented interaction.        |
| 5      | Emotional stability    | Big Five-style     | Calmness and resilience under disagreement or uncertainty.        |
| 6      | Turn-taking preference | Conversation style | Preference for balanced turns versus free-flowing interruption.   |
| 7      | Directness             | Conversation style | Preference for explicit, direct language versus indirect framing. |
| 8      | Debate comfort         | Conversation style | Comfort with challenge, disagreement and argument.                |
| 9      | Humour orientation     | Conversation style | Preference for playful or humorous interaction.                   |
| 10     | Self-disclosure        | Conversation style | Comfort sharing personal experiences within boundaries.           |
| 11     | Listening emphasis     | Conversation style | Preference for listening depth and reflective response.           |
| 12     | Evidence orientation   | Epistemic style    | Preference for evidence, examples and verifiability.              |
| 13     | Abstraction            | Epistemic style    | Preference for theoretical and conceptual discussion.             |
| 14     | Ambiguity tolerance    | Epistemic style    | Comfort with uncertain or multi-perspective questions.            |
| 15     | Novelty seeking        | Epistemic style    | Preference for unfamiliar topics and unexpected prompts.          |
| 16     | Reflective speed       | Epistemic style    | Preference for slow reflection versus fast spontaneous response.  |
| 17     | Tradition–change       | Values/topic axis  | Preference toward continuity or change, without moral ranking.    |
| 18     | Individual–community   | Values/topic axis  | Preference for individual or collective framing.                  |
| 19     | Practical–theoretical  | Values/topic axis  | Preference for applied or conceptual treatment.                   |
| 20     | Structure–flexibility  | Values/topic axis  | Preference for defined rules or open exploration.                 |
| 21     | Consensus–competition  | Values/topic axis  | Preference for collaborative agreement or competitive challenge.  |
| 22     | Local–global           | Values/topic axis  | Preference for local context or global comparison.                |
| 23     | Science interest       | Interest family    | Interest in natural and formal sciences.                          |
| 24     | Technology interest    | Interest family    | Interest in software, engineering and technology.                 |
| 25     | Culture interest       | Interest family    | Interest in arts, heritage and cultural practices.                |
| 26     | Philosophy interest    | Interest family    | Interest in ethics, meaning and abstract reasoning.               |
| 27     | Society interest       | Interest family    | Interest in social systems and public issues.                     |
| 28     | Creativity interest    | Interest family    | Interest in imagination, design and creative tasks.               |
| 29     | Daily-life interest    | Interest family    | Interest in relationships, work, habits and ordinary experience.  |
| 30     | Entertainment interest | Interest family    | Interest in games, media and popular entertainment.               |
| 31     | Session intensity      | Session preference | Desired emotional and argumentative intensity.                    |
| 32     | Session depth          | Session preference | Desired depth and complexity of the session.                      |

## 10.3 Assessment content pack

The final 100 item statements and the 100×32 signed-weight matrix are controlled content artefacts named Assessment Content Pack ACP-1. They are not fabricated by the application at runtime. ACP-1 cannot be marked Production Approved until bilingual cognitive review, pilot testing, reliability analysis, proxy/fairness review and predictive validation are complete.

| **ACP-1 element** | **Requirement**                                                                                     |
|-------------------|-----------------------------------------------------------------------------------------------------|
| Item identifiers  | Stable ID, version, language, wording, response labels and lifecycle state.                         |
| Weights           | Signed weight for each of 32 dimensions; every dimension must have sufficient independent coverage. |
| Reverse keys      | Explicitly identified and tested.                                                                   |
| Consistency pairs | Semantically paired or opposed items used only as quality signals.                                  |
| Item quality      | Pilot-derived quality coefficient from 0 to 1.                                                      |
| Localisation      | Arabic is independently reviewed for meaning, not merely translated word-for-word.                  |
| Sensitivity       | No unnecessary health, religion, ethnicity, disability, exact location or other protected data.     |
| Publication       | Two-person approval and immutable version hash.                                                     |

## 10.4 Vector calculation

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>For item i and dimension k:<br />
<br />
s_i ∈ {-1,+1}<br />
coverage_k = Σ answered |w_i,k| / Σ all |w_i,k|<br />
raw_k = Σ answered (w_i,k × s_i) / Σ answered |w_i,k|<br />
vector_k = clamp(raw_k, -1, +1)<br />
<br />
If the denominator is zero:<br />
vector_k = 0<br />
confidence_k = 0</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

The transformation is deterministic for an assessment and vector version. Floating-point implementation must use a documented precision and golden test vectors so Android and backend calculations cannot diverge.

## 10.5 Confidence calculation

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>answered_ratio = answered_items / expected_items<br />
consistency = 1 - weighted_contradiction_rate<br />
coverage_k = weighted answered coverage for dimension k<br />
item_quality_k = weighted mean calibration quality of contributing items<br />
<br />
confidence_k = clamp(<br />
0.35 × coverage_k +<br />
0.30 × consistency +<br />
0.20 × answered_ratio +<br />
0.15 × item_quality_k,<br />
0, 1<br />
)</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

- A production assessment normally requires all 100 mandatory items; partial vectors are not eligible for random matching.

- Implausibly fast completion, contradictory pairs and excessive one-sided responding lower confidence or create quality flags; they do not automatically accuse or ban the user.

- Interest and session-preference dimensions may be refreshed through explicit user controls without recomputing stable dimensions, but the combined vector receives a new version.

- Retake cooldown is 30 days unless a major content version or support-approved correction applies.

## 10.6 Assessment validation programme

| **Stage**             | **Minimum evidence**                                                                                                         |
|-----------------------|------------------------------------------------------------------------------------------------------------------------------|
| Expert review         | Item clarity, dimension coverage, sensitivity and non-diagnostic wording reviewed by qualified specialists.                  |
| Cognitive interviews  | English and Arabic adults explain item meaning and response reasoning; ambiguous items are revised.                          |
| Pilot                 | Sufficient sample to assess completion, distributions, consistency, item behaviour and language differences.                 |
| Product validity      | Vector similarity and subdimensions are compared with post-battle satisfaction, safety and completion, not medical outcomes. |
| Fairness/proxy review | Check whether protected groups experience systematically worse confidence, matching or safety outcomes.                      |
| Release monitoring    | Drift, retake behaviour, item abandonment and outcome correlation are reviewed continuously.                                 |

# 11. Matchmaking algorithm

## 11.1 Queue partitions and hard filters

| queue:{language}:{mode}:{competitionVersionOrRandom}:{protocolTier}:{regionGroup} |
|-----------------------------------------------------------------------------------|

Hard filters execute before any similarity calculation. They are never relaxed to reduce waiting time.

- Active adult account with required policies accepted.

- No suspension, ban, deletion or incompatible client protocol.

- Complete valid assessment for random mode.

- Same language and compatible mode/competition version.

- Microphone permission and current availability.

- No block edge or approved severe-pair exclusion.

- Compatible content boundaries.

- No current queue, reservation or battle conflict.

## 11.2 Confidence-aware affinity similarity

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>For dimensions k = 1..32:<br />
effectiveWeight_k = baseWeight_k × min(confidenceA_k, confidenceB_k)<br />
<br />
weightedCosine =<br />
Σ effectiveWeight_k × A_k × B_k<br />
/ (sqrt(Σ effectiveWeight_k × A_k²) × sqrt(Σ effectiveWeight_k × B_k²))<br />
<br />
affinitySimilarity = (weightedCosine + 1) / 2</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

If either weighted norm is zero, affinity similarity is unavailable and the candidate is not selected for random mode. Base dimension weights are versioned configuration and cannot use protected attributes.

## 11.3 Exact pair score

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>pairScore =<br />
0.55 × affinitySimilarity +<br />
0.15 × interestSimilarity +<br />
0.10 × conversationPreferenceCompatibility +<br />
0.10 × waitingFairness +<br />
0.05 × networkSuitability +<br />
0.05 × controlledDiversity<br />
- recentRematchPenalty<br />
- safetyRiskPenalty</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

| **Component**              | **Definition**                                                                                             |
|----------------------------|------------------------------------------------------------------------------------------------------------|
| Affinity similarity        | Confidence-aware similarity of the 32-dimensional vectors.                                                 |
| Interest similarity        | Overlap of consented interest dimensions and current topic preferences.                                    |
| Conversation compatibility | Compatibility of turn-taking, directness, debate, listening, intensity and depth.                          |
| Waiting fairness           | Monotonic bonus based on the longer-waiting participant without overriding hard filters.                   |
| Network suitability        | Coarse region and predicted media viability; never nationality or ethnicity.                               |
| Controlled diversity       | Small reward for moderate differences on non-sensitive dimensions that may improve conversation variety.   |
| Recent rematch penalty     | Reduces repeated pairing unless both explicitly request a permitted rematch.                               |
| Safety risk penalty        | Risk signal may reduce or prohibit a candidate according to approved policy; high-risk cases are excluded. |

## 11.4 Threshold and waiting policy

| **Queue age**       | **Minimum pair score** | **Behaviour**                                                       |
|---------------------|------------------------|---------------------------------------------------------------------|
| 0–89 seconds        | 0.62                   | Prefer high compatibility.                                          |
| 90–179 seconds      | 0.55                   | Relax soft similarity only.                                         |
| 180 seconds or more | 0.48                   | Broaden compatible candidate set while preserving all hard filters. |

Thresholds are initial configuration values, not scientific constants. They must be simulated and validated before launch and may change only through a versioned configuration release.

## 11.5 Candidate retrieval and scale

- Use exact scan and exact ranking when the eligible partition contains at most 10,000 active candidates or meets the measured latency target.

- Above the measured threshold, retrieve an approximate top candidate set using pgvector/HNSW, then perform exact pair scoring and all eligibility checks.

- Initial approximate candidate count is 100 and is tuned through recall and latency testing.

- Tie-breaking order is longer wait time, fewer recent rematches, higher vector confidence and finally cryptographically secure random tie selection.

## 11.6 Atomic reservation

> 1\. Revalidate both accounts, block graph, queue ownership and active-battle state.
>
> 2\. Acquire an atomic two-user reservation in Redis using a Lua script or equivalent transaction.
>
> 3\. Create a 20-second acceptance lease and durable match audit record.
>
> 4\. Remove both queue entries atomically.
>
> 5\. If either declines or times out, release the reservation and return the eligible participant according to cooldown policy.
>
> 6\. A user cannot hold two active reservations or battles.

## 11.7 Queue abuse and fairness controls

- Join/cancel velocity limits and exponential cooldowns prevent queue manipulation.

- Repeated acceptance refusal, disconnect farming, coordinated pairs and device/account clusters become risk signals.

- No user-facing explanation reveals another person’s vector or safety status.

- Wait fairness is monitored by percentiles and starvation rate, not only average time.

# 12. Competition recommendation and question selection

## 12.1 Pair centroid

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>pairCentroid = normalize((vectorA + vectorB) / 2)<br />
<br />
For a dimension with confidence below 0.35 for either participant,<br />
its recommendation weight is reduced by 50%.</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

## 12.2 Competition score

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>competitionScore =<br />
0.60 × cosine(pairCentroid, competitionVector) +<br />
0.15 × combinedInterestRelevance +<br />
0.10 × novelty +<br />
0.10 × historicalQuality +<br />
0.05 × currentAvailability<br />
- seenPenalty<br />
- boundaryPenalty<br />
- safetyPenalty</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

- Boundary and safety exclusions are hard filters, not merely negative weights.

- A competition must have at least ten active eligible questions for the pair.

- Historical quality uses completion, report and satisfaction metrics with minimum sample thresholds.

- Availability is bucketed and cannot reveal an identifiable waiting participant.

## 12.3 Four-option diversity

After ranking, maximal marginal relevance selects four options so that the set is relevant but not four near-duplicates.

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>MMR(candidate) =<br />
0.75 × relevance(candidate)<br />
- 0.25 × maxSimilarity(candidate, alreadySelected)</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

## 12.4 Question selection

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>questionScore =<br />
0.45 × pairAffinityAlignment +<br />
0.20 × competitionFit +<br />
0.15 × novelty +<br />
0.10 × difficultyBalance +<br />
0.10 × setDiversity</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

> 1\. Filter by active version, language, safety, content boundaries and competition membership.
>
> 2\. Exclude questions already selected in the battle.
>
> 3\. Exclude questions recently seen by either participant when sufficient alternatives exist.
>
> 4\. Rank with the versioned formula and choose ten through a server-held unpredictable seed.
>
> 5\. Balance difficulty, topic diversity and pair alignment across the set.
>
> 6\. Persist the ten exact question versions before the first round.
>
> 7\. Allow authorised audit reproduction from the protected seed and version, but never disclose the seed to clients.

# 13. Competition and question catalogue

## 13.1 Lifecycle

| **State** | **Meaning**                                                    | **Permitted actions**                                            |
|-----------|----------------------------------------------------------------|------------------------------------------------------------------|
| Draft     | Incomplete authoring state                                     | Edit; not visible to participants.                               |
| Review    | Submitted for bilingual, safety and product review             | Reviewer comments; author cannot approve own work.               |
| Approved  | Approved but not necessarily active                            | Schedule activation or return to draft through versioned change. |
| Active    | Eligible for discovery and battle selection                    | Only emergency suspension; edits create a new version.           |
| Suspended | Immediately ineligible due to safety, legal or quality concern | Investigate, revise through new version or retire.               |
| Retired   | No longer served                                               | Historical battles retain reference.                             |

## 13.2 Competition schema

- Stable ID and immutable version ID.

- English and Arabic title, description and examples.

- Category, subcategory, tags, difficulty, expected duration and content warnings.

- Exactly 32 affinity values and optional interest metadata.

- Minimum and target question-pool size.

- Safety classification and adult-content policy.

- Activation window, lifecycle status and kill-switch status.

- Creator, reviewers, approver, timestamps and change reason.

## 13.3 Question schema

- Stable ID and immutable version ID.

- Independent English and Arabic prompt.

- Short participant-facing scoring guidance; no hidden AI rubric.

- Difficulty, expected answer time, content warning and safety classification.

- Exactly 32 affinity-target values or a documented neutral target.

- Tags, competition membership, exclusions and lifecycle state.

- Creator, reviewers, approver, source/licence and version history.

## 13.4 Content quality gates

- Clear, singular prompt without double meaning unless ambiguity is intentional and disclosed.

- No unnecessary collection of protected or sensitive personal information.

- No content that encourages illegal activity, self-harm, sexual exploitation, hate or targeted harassment.

- Bilingual equivalence is reviewed by qualified human reviewers.

- A competition cannot activate with fewer than ten eligible questions and should have at least thirty for healthy novelty.

- Questions with elevated report, abandonment or confusion rates are automatically flagged for review.

# 14. Battle protocol, peer scoring, strikes and progression

<img src="Minduel_Knowledge_Base_V2.0_assets/media/image2.png" title="Minduel battle state diagram showing connection, question turns, concealed peer scoring, simultaneous reveal, fairness confirmation, discussion, readiness and final result states" style="width:6.61417in;height:0.99144in" alt="Minduel battle state diagram showing connection, question turns, concealed peer scoring, simultaneous reveal, fairness confirmation, discussion, readiness and final result states." />

*Figure 2 — Authoritative battle and round state flow*

## 14.1 Standard battle structure

A normal battle contains ten rounds. Each round uses the same question for both participants, alternates the first speaker, records two peer scores, reveals both scores simultaneously, collects two fairness responses, stores any strikes without disclosure, permits unscored discussion and waits for readiness.

## 14.2 Default timers

| **Timer**             | **Default**                        | **Rule**                                                                             |
|-----------------------|------------------------------------|--------------------------------------------------------------------------------------|
| Match acceptance      | 20 seconds                         | Both must accept; timeout releases the reservation.                                  |
| Audio connection      | 15 seconds before recovery UI      | Failure may retry within the overall match lease.                                    |
| Answer turn           | 90 seconds                         | Warning at 75 seconds; timeout creates a no-answer score of 0 for that speaker.      |
| Peer-score submission | 30 seconds plus 15-second reminder | Continued non-response enters unresponsive/disconnect handling; no fabricated score. |
| Fairness response     | 20 seconds                         | Timeout records NoResponse and creates no strike.                                    |
| Discussion soft timer | 60 seconds                         | May end early; mutual extension up to 180 seconds.                                   |
| Next-round readiness  | 60 seconds                         | Reminder, then unresponsive handling; no strike.                                     |
| Disconnect grace      | 60 seconds                         | State remains authoritative; participant may reconnect and replay.                   |

## 14.3 Peer-score protocol

> 1\. The first speaker answers.
>
> 2\. The listener assigns one integer score from 0 to 10 and submits it.
>
> 3\. The server validates membership, state, round, opponent, range and uniqueness, then locks the score.
>
> 4\. The second speaker answers without seeing the received score.
>
> 5\. The first speaker assigns and submits the second score.
>
> 6\. The server locks the second score and reveals each participant’s received score simultaneously.
>
> 7\. Scores are final and cannot be edited or withdrawn.

## 14.4 Fairness responses and hidden strikes

- After reveal, each participant answers whether the received score was Fair or Unfair.

- Fair creates no strike.

- Unfair creates exactly one strike against the scorer.

- The disputed score remains in the raw total.

- No participant is told when a strike is created against them.

- No current strike total or automatic-loss status is shown or transmitted during the battle.

- The result page reveals the final strike total against both participants.

- Version 1 does not show which specific rounds were marked Unfair, reducing targeted retaliation after the battle.

## 14.5 Score, penalty and result formulas

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>RawScore(u) = Σ roundScore(u, r), r=1..10<br />
0 ≤ RawScore(u) ≤ 100<br />
<br />
StrikePenalty(u) = 10 if StrikesReceived(u) ≥ 3 else 0<br />
AdjustedScore(u) = max(0, RawScore(u) - StrikePenalty(u))<br />
<br />
AutomaticLoss(u) = StrikesReceived(u) ≥ 5</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

> 1\. If both participants have automatic loss, declare DoubleDisqualification.
>
> 2\. If exactly one participant has automatic loss, the other participant wins regardless of score.
>
> 3\. Otherwise compare adjusted scores.
>
> 4\. Higher adjusted score wins.
>
> 5\. Equal adjusted scores produce a tie.

## 14.6 Experience and titles

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>ExperienceGain = AdjustedScore(winner) × 0.01<br />
NewExperience = min(1000.00, PreviousExperience + ExperienceGain)<br />
TitleIndex = min(floor(NewExperience / 100), 9)</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

Only an ordinary numeric winner or an automatic-loss winner receives experience. Version 1 awards no experience for forfeits, cancellations, ties or double disqualification to reduce abuse and farming.

| **Experience** | **English title** | **Arabic title**                                             |
|----------------|-------------------|--------------------------------------------------------------|
| 0.00–99.99     | Starter           | <span dir="rtl">مبتدئ</span>                                 |
| 100.00–199.99  | Explorer          | <span dir="rtl">مستكشف</span>                                |
| 200.00–299.99  | Conversationalist | <span dir="rtl">محاور</span>                                 |
| 300.00–399.99  | Challenger        | <span dir="rtl">متحدٍ</span>                                  |
| 400.00–499.99  | Thinker           | <span dir="rtl">مفكر</span>                                  |
| 500.00–599.99  | Strategist        | <span dir="rtl">استراتيجي</span>                             |
| 600.00–699.99  | Scholar           | <span dir="rtl">باحث</span>                                  |
| 700.00–799.99  | Expert Player     | <span dir="rtl">لاعب</span> <span dir="rtl">خبير</span>      |
| 800.00–899.99  | Champion          | <span dir="rtl">بطل</span>                                   |
| 900.00–1000.00 | Master Player     | <span dir="rtl">اللاعب</span> <span dir="rtl">المتمكن</span> |

## 14.7 Result-page contract

- Both public aliases and curated avatars.

- Raw score for each participant.

- Final strikes received by each participant.

- Ten-point penalty where applicable.

- Adjusted score for each participant.

- Automatic-loss or double-disqualification status.

- Winner, loser, tie or double-disqualification result.

- Experience awarded and updated total/title for the winner.

- Optional round-by-round peer scores without per-round fairness disclosure.

- Report, block, return home and support options.

## 14.8 State and transaction invariants

- A round cannot have more than one accepted score from each participant.

- A score cannot be revealed before both are locked.

- A fairness response cannot exist before the corresponding score reveal.

- A strike can be generated only by an accepted Unfair response.

- The server never sends live strike totals.

- A result can be finalised once only.

- Experience can be awarded once only and in the same transaction as finalisation.

- All state-changing commands include clientCommandId and expected sequence/version.

# 15. Trust, safety, moderation and appeals

## 15.1 Community rules

- No threats, intimidation, harassment, bullying or targeted humiliation.

- No hate speech or dehumanising conduct based on protected characteristics.

- No sexual harassment, sexual solicitation, exploitation or non-consensual sexual content.

- No requests for contact details, exact location, financial data, credentials or private identity.

- No doxxing, impersonation, fraud, extortion or illegal-activity facilitation.

- No encouragement of self-harm, violence or dangerous acts.

- No automated participation, score manipulation, strike manipulation, collusion or progression farming.

- No attempts to bypass blocks, sanctions, age restrictions or safety systems.

## 15.2 Participant controls

| **Control**    | **Availability**                                   | **Effect**                                                         |
|----------------|----------------------------------------------------|--------------------------------------------------------------------|
| Mute           | All live states                                    | Stops local microphone transmission immediately.                   |
| Leave          | All live states                                    | Ends local participation without requiring opponent consent.       |
| Report         | During battle and after exit/result                | Creates a safety case with battle/round context and optional note. |
| Block          | During battle, result, history and profile context | Immediately prevents future discovery and matching.                |
| Emergency exit | All live states                                    | Leaves, blocks and opens a streamlined severe-report path.         |

## 15.3 Evidence model without recording

Because raw calls are not recorded, moderation relies on report timing, battle and round metadata, peer scores, fairness responses, blocks, repeated behavioural patterns, connection events, account history and optional reporter notes. The service must not imply that it can reconstruct spoken content when it cannot.

## 15.4 Enforcement ladder

| **Level**             | **Examples**                                                        | **Possible action**                                                            |
|-----------------------|---------------------------------------------------------------------|--------------------------------------------------------------------------------|
| Informational         | First low-severity concern, unclear misunderstanding                | Education or no action.                                                        |
| Warning               | Confirmed minor harassment, repeated boundary pushing               | Formal warning and policy acknowledgement.                                     |
| Temporary restriction | Repeated reports, queue abuse, score/strike manipulation            | Cooldown, queue restriction or temporary suspension.                           |
| Suspension            | Serious harassment, coordinated abuse, ban evasion                  | Time-limited account suspension and session revocation.                        |
| Permanent ban         | Credible threats, exploitation, severe hate, persistent ban evasion | Permanent account ban and risk-linked prevention controls.                     |
| Emergency escalation  | Credible imminent harm or legally reportable conduct                | Immediate containment and legal/emergency escalation under approved procedure. |

## 15.5 Moderation workflow

> 1\. Receive and validate report; preserve relevant minimised metadata.
>
> 2\. Assign severity and response target.
>
> 3\. Check immediate safety controls and linked cases.
>
> 4\. Review only the minimum information required for the decision.
>
> 5\. Record finding, reason code, evidence basis and action.
>
> 6\. Notify the affected account with sufficient explanation unless prohibited for safety or law.
>
> 7\. Provide appeal path where policy permits.
>
> 8\. A different authorised reviewer decides the appeal for significant sanctions.
>
> 9\. Monitor recurrence, false positives and moderator quality.

## 15.6 Safety service levels

| **Severity**                               | **Initial review target**          | **Containment target**                                |
|--------------------------------------------|------------------------------------|-------------------------------------------------------|
| Critical credible imminent harm            | 15 minutes during staffed coverage | Immediate feature/account containment and escalation. |
| High threats, exploitation, severe hate    | 2 hours                            | Same business day action target.                      |
| Medium harassment or repeated manipulation | 24 hours                           | Within 48 hours.                                      |
| Low ordinary conduct complaints            | 72 hours                           | Within 7 days.                                        |

## 15.7 Safety release requirements

- Named Trust and Safety owner and moderator staffing plan.

- English and Arabic community rules, report reasons and action notices.

- Moderator training, quality sampling and access reviews.

- Abuse simulations covering harassment, retaliation, collusion, ban evasion and false reporting.

- Escalation contacts and incident commander coverage.

- Dashboards for reports, block rate, severe backlog, repeat offenders and false-positive appeals.

# 16. Anti-spam, automation, collusion and progression-fraud controls

## 16.1 Abuse actors and signals

Anti-abuse decisions use multiple bounded signals across account, device, IP/network, session, queue, match pair and behavioural history. No single device-integrity or network signal is sufficient for permanent sanction without corroboration or human review, except where technically necessary to block an active attack.

| **Threat**                 | **Signals**                                                                                    | **Preventive and detective controls**                                                  |
|----------------------------|------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------|
| Automated account creation | IP/device velocity, disposable identities, integrity signals, repeated patterns                | Rate limits, progressive challenge, provider verification, cooldown and manual review. |
| Credential stuffing        | Failed-login velocity, breached-credential indicators where lawfully available, device changes | Provider authentication, passkeys, throttling, risk step-up and session revocation.    |
| Queue spam                 | Rapid join/cancel, multi-queue attempts, acceptance refusal                                    | One active queue, cooldown, exponential delay and risk scoring.                        |
| Reconnect/event flood      | High event frequency, invalid sequences, repeated reconnects                                   | Per-connection quotas, sequence validation, backoff and disconnect.                    |
| Report spam                | Unusually high report volume, low confirmation rate, coordinated targets                       | Per-window limits, trust weighting, reviewer protection and abuse sanctions.           |
| Score sabotage             | Persistent 0–1 scoring independent of answer/order, high received strike rate                  | Pattern analytics, trust review, queue restriction and education/sanction.             |
| Strike retaliation         | Reciprocal Unfair patterns, timing correlation, repeated pair behaviour                        | Concealed strikes, pair separation, analytics and review.                              |
| Progression farming        | Repeated account pairs, maximum scores, engineered automatic losses, device clusters           | No forfeit experience, pair/rematch limits, cluster detection and award holds.         |
| Ban evasion                | Linked devices, providers, network patterns and behavioural similarity                         | Risk-based re-registration restriction and human review.                               |
| Alias advertising          | URLs, handles, phone/email patterns and repeated changes                                       | Unicode-normalised validation, contact-detail detection and rate limits.               |

## 16.2 Initial configurable limits

| **Action**             | **Key**              | **Initial limit**                                  | **Response**                                        |
|------------------------|----------------------|----------------------------------------------------|-----------------------------------------------------|
| Registration           | IP                   | 5/hour, 20/day                                     | Challenge or temporary deny; stricter under attack. |
| Registration           | Device risk identity | 3/day                                              | Challenge and review.                               |
| Authentication failure | Account + IP         | 10/15 minutes                                      | Progressive delay; do not reveal account existence. |
| Queue join             | Account              | 20/10 minutes                                      | Exponential cooldown.                               |
| Queue cancel           | Account              | 15/10 minutes                                      | Cooldown and risk signal.                           |
| Match decline/timeout  | Account              | 5/hour                                             | Temporary random-match cooldown.                    |
| WebSocket commands     | Connection           | 30/second burst, 10/second sustained               | Throttle, then disconnect.                          |
| Peer-score submit      | Account/battle       | One accepted per round                             | Reject duplicates idempotently.                     |
| Fairness response      | Account/score        | One accepted                                       | Reject duplicate or stale response.                 |
| Report creation        | Account              | 10/day; severe emergency path separately protected | Cooldown and abuse review.                          |
| Alias change           | Account              | 3/30 days                                          | Reject until cooldown expires.                      |
| Data export            | Account              | 2/7 days                                           | Reauthentication and queueing.                      |
| Deletion request       | Account              | 1 active request                                   | Idempotent existing-request response.               |

Exact thresholds are security configuration, not public promises. They must be tuned from observed traffic, false positives and attack testing.

## 16.3 Fairness and fraud protections for progression

- Experience is not awarded for forfeits, cancellations, ties or double disqualification.

- A participant pair cannot earn progression from repeated direct rematches beyond the approved cooling policy.

- Suspicious experience awards can be placed on a temporary review hold before the visible total changes.

- Administrative experience correction requires dual approval, reason code and immutable audit event.

- Fraud detection cannot silently alter a completed peer score; it may invalidate progression through a separately recorded integrity action.

# 17. Input validation, canonicalisation and error handling

## 17.1 Validation principles

| **ID**  | **Principle**                          | **Requirement**                                                                                                                     |
|---------|----------------------------------------|-------------------------------------------------------------------------------------------------------------------------------------|
| VAL-001 | All input is untrusted                 | UI, REST, WebSocket, deep link, intent, push payload, provider token, database import and admin entry are validated.                |
| VAL-002 | Server is authoritative                | Client validation improves UX but never replaces backend validation.                                                                |
| VAL-003 | Validate before normalise where needed | Reject malformed encodings and dangerous control characters, then apply defined canonical normalisation.                            |
| VAL-004 | Allow-list                             | Identifiers, enums, language, states and content types use explicit allow-lists.                                                    |
| VAL-005 | Bounds                                 | Strings, arrays, numbers, JSON nesting, request size and event frequency have explicit limits.                                      |
| VAL-006 | Contextual encoding                    | Output is encoded for the destination; sanitisation is not used as a substitute for encoding or parameterised APIs.                 |
| VAL-007 | Domain validation                      | Transport-valid input must also satisfy account, state, ownership and business invariants.                                          |
| VAL-008 | Safe errors                            | Errors use stable codes and localised messages without stack traces, secrets, account existence or anti-abuse threshold disclosure. |
| VAL-009 | Unicode safety                         | User text uses UTF-8, NFKC normalisation where appropriate and rejects prohibited bidi/control characters.                          |
| VAL-010 | No mass assignment                     | DTOs expose explicit writable fields; persistence entities are never directly bound to requests.                                    |

## 17.2 Global transport limits

| **Surface**       | **Limit / rule**                                                                                                     |
|-------------------|----------------------------------------------------------------------------------------------------------------------|
| REST request body | Default 64 KiB; explicitly approved content/admin imports use separate endpoints and limits.                         |
| JSON nesting      | Maximum depth 20; maximum collection length defined per DTO.                                                         |
| HTTP headers      | Bound total and individual sizes; reject duplicate security-sensitive headers.                                       |
| Content type      | Application/json for JSON APIs; exact allow-list for other endpoints.                                                |
| WebSocket frame   | Maximum 16 KiB control frame; binary audio is prohibited.                                                            |
| WebSocket schema  | Every event includes schemaVersion, type, clientCommandId, battleId where applicable and strictly validated payload. |
| Text encoding     | Valid UTF-8 only; reject invalid byte sequences and null characters.                                                 |
| Timestamps        | ISO-8601/RFC3339 UTC input only where clients are permitted to send time; server time remains authoritative.         |
| Identifiers       | Canonical UUID/ULID format selected once; no free-form object identifiers.                                           |
| Pagination        | Maximum page size 100; cursor-based pagination preferred for large collections.                                      |

## 17.3 Field-level validation matrix

| **Input**                | **Type**             | **Length/range**                     | **Allow-list / rule**                                                                  | **Normalisation**                           | **Error code**            |
|--------------------------|----------------------|--------------------------------------|----------------------------------------------------------------------------------------|---------------------------------------------|---------------------------|
| language                 | Enum                 | Required                             | en, ar                                                                                 | No normalisation                            | LANGUAGE_UNSUPPORTED      |
| alias                    | Unicode string       | 3–30 grapheme clusters               | Letters, numbers, spaces and approved punctuation; no contact details or bidi controls | Trim + NFKC + whitespace collapse           | ALIAS_INVALID             |
| profile bio if enabled   | Unicode string       | 0–300 grapheme clusters              | No URLs/contact details in V1                                                          | Trim + NFKC                                 | PROFILE_TEXT_INVALID      |
| email magic-link address | String               | 3–254 chars                          | Standards-compliant address; case-normalise domain only                                | Trim; IDN handling through approved library | EMAIL_INVALID             |
| assessment item ID       | Identifier           | Exact format                         | Must belong to active assessment version                                               | None                                        | ASSESSMENT_ITEM_INVALID   |
| binary answer            | Enum                 | Required                             | -1 or +1 / approved option IDs                                                         | None                                        | ASSESSMENT_ANSWER_INVALID |
| competition ID/version   | Identifier           | Required                             | Active or permitted historical ID                                                      | None                                        | COMPETITION_INVALID       |
| search query             | Unicode string       | 0–100 grapheme clusters              | No control chars; not executed as query syntax                                         | Trim + NFKC                                 | SEARCH_INVALID            |
| peer score               | Integer              | 0–10                                 | Whole numbers only                                                                     | None                                        | SCORE_OUT_OF_RANGE        |
| fairness response        | Enum                 | Required during window               | FAIR or UNFAIR                                                                         | Upper-case enum mapping                     | FAIRNESS_INVALID          |
| report reason            | Enum                 | Required                             | Approved reason IDs                                                                    | None                                        | REPORT_REASON_INVALID     |
| report note              | Unicode string       | 0–1000 grapheme clusters             | Reject null/control chars; output-encode in admin UI                                   | Trim + NFKC                                 | REPORT_NOTE_INVALID       |
| clientCommandId          | UUID/ULID            | Required for state-changing commands | Canonical format and unique per client action                                          | Lower/canonical                             | COMMAND_ID_INVALID        |
| battle sequence          | Non-negative integer | Required for real-time commands      | Within current or permitted replay window                                              | None                                        | SEQUENCE_INVALID          |
| push token               | Opaque string        | 1–4096 bytes                         | Provider-specific safe validation; never log                                           | None                                        | PUSH_TOKEN_INVALID        |
| admin content import     | Structured file      | Approved size and format             | Schema, MIME, magic bytes, row limits and malware scan                                 | Canonical parser                            | IMPORT_INVALID            |

## 17.4 Validation order

> 1\. Edge rejects malformed protocol, unsupported method, excessive size and invalid content type.
>
> 2\. Deserializer enforces strict schema and rejects unknown security-sensitive fields.
>
> 3\. Bean Validation checks type, nullability, range and size.
>
> 4\. Canonicalisation applies only to fields whose policy defines it.
>
> 5\. Domain service verifies ownership, state, version, uniqueness and cross-field invariants.
>
> 6\. Persistence constraints provide a final integrity boundary.
>
> 7\. Errors return stable code, correlation ID and safe localised message.

## 17.5 Injection and output safety

- JPA queries use parameter binding; dynamic sort/filter values come from allow-lists.

- No shell command is constructed from user input.

- Admin UI uses framework escaping and contextual output encoding; user text is never inserted as raw HTML.

- CSV exports neutralise spreadsheet-formula injection.

- Log fields are structured and control characters are escaped to prevent log injection.

- Deserialisation uses explicit DTOs and polymorphic type allow-lists; native Java serialisation is prohibited.

# 18. DDoS, resource-exhaustion and availability protection

## 18.1 Layered protection model

| **Layer**           | **Controls**                                                                                                                                                |
|---------------------|-------------------------------------------------------------------------------------------------------------------------------------------------------------|
| DNS and edge        | Managed resilient DNS, Anycast/CDN where applicable, volumetric DDoS service, TLS termination, geo/ASN intelligence used only for security and routing.     |
| WAF / API gateway   | Method and path allow-lists, body limits, bot rules, per-IP/account/device quotas, connection caps and emergency deny rules.                                |
| Application API     | Bulkheads, bounded executors, timeouts, backpressure, circuit breakers, request budgets, database pool protection and graceful degradation.                 |
| WebSocket           | Authenticated upgrade, per-account connection cap, frame size, command-rate limit, idle timeout, sequence validation and fast disconnect for abusive peers. |
| Queues and matching | One queue entry, bounded partitions, join/cancel cooldowns, worker concurrency limits and admission control.                                                |
| LiveKit SFU         | Authenticated short-lived grants, room/participant limits, bandwidth limits, node autoscaling and region isolation.                                         |
| TURN                | Authenticated allocations, per-account/IP allocation and bandwidth limits, UDP/TLS separation and capacity alarms.                                          |
| Database / Redis    | Connection caps, query timeouts, slow-query controls, memory policies, bounded keys/TTLs and no unbounded user-driven cardinality.                          |
| Operations          | Attack dashboards, provider contacts, runbook, feature kill switches, cost alarms and post-attack recovery checks.                                          |

## 18.2 Admission and degradation priorities

> 1\. Protect authentication, block/report, active battle consistency and account-security operations first.
>
> 2\. Reduce or disable expensive discovery details and non-essential analytics before degrading safety controls.
>
> 3\. Pause new random matching before jeopardising active battle state.
>
> 4\. Limit new LiveKit rooms while preserving existing rooms when capacity is threatened.
>
> 5\. Disable optional catalogue assets and recommendations before core queue or result operations.
>
> 6\. Never disable blocking, reporting, account suspension or audit to meet availability or cost goals.

## 18.3 DDoS runbook requirements

- Define attack classifications: volumetric network, protocol exhaustion, L7 HTTP, WebSocket flood, queue abuse, LiveKit/TURN exhaustion and cost attack.

- Maintain 24×7 provider escalation contacts and authority to enable emergency controls.

- Record normal baselines and alert thresholds for requests, connections, allocations, bandwidth, error rate and cost.

- Exercise tabletop and controlled load scenarios at least twice yearly.

- After attack, verify data integrity, queue cleanup, battle recovery, rate-limit state and unexpected cost before normal operation.

## 18.4 Kill switches

| **Switch**           | **Effect**                                                                                                 |
|----------------------|------------------------------------------------------------------------------------------------------------|
| KS-RANDOM-MATCH      | Prevents new random queue joins while leaving profile, safety and active battles available.                |
| KS-COMPETITION-QUEUE | Prevents new exact-competition queue joins.                                                                |
| KS-NEW-BATTLES       | Allows active battles to complete but creates no new battle.                                               |
| KS-AUDIO             | Stops new media grants; active rooms may be terminated only under incident procedure.                      |
| KS-PEER-SCORING      | Pauses new battles; existing incomplete battles end without progression if integrity cannot be guaranteed. |
| KS-PROGRESSION       | Finalises results but places experience awards in a durable pending state.                                 |
| KS-CATALOGUE         | Serves only a safe approved fallback catalogue.                                                            |

# 19. Security architecture and threat model

## 19.1 Assurance targets

- Backend and admin portal: OWASP ASVS 5.0.0 Level 2 as the minimum, plus selected Level 3 controls for authentication, administration, cryptography, sensitive data and audit.

- Android: all applicable OWASP MASVS control groups with evidence mapped to MASTG tests; no claim of compliance without completed evidence.

- Secure development: NIST SSDF 1.1 final baseline, with the 1.2 draft monitored but not treated as final.

- OAuth native flows: external user agent and PKCE where applicable; no embedded provider secret.

## 19.2 Authentication and session security

- Prefer passkeys and Sign in with Google through Credential Manager. Passwords are not a primary flow.

- Backend validates issuer, audience, signature, nonce, token age and approved app origin/package binding where available.

- Access tokens are short-lived, with an initial maximum lifetime of 10 minutes.

- Refresh tokens rotate on use, are device-bound where feasible and have a maximum absolute lifetime of 30 days.

- Reuse detection revokes the token family and requires reauthentication.

- Sensitive actions—deletion, export, identity change and session revocation—require recent authentication.

- Users can view and terminate active sessions; bans and deletion revoke sessions immediately.

## 19.3 Authorisation

- Every endpoint and WebSocket command verifies authenticated principal, account status, object ownership, role, state and purpose.

- Identifiers are never treated as authorisation.

- Administration roles are least privilege and separated across content, moderation, privacy, support and system administration.

- High-risk administrative actions require dual approval or step-up authentication.

- Privileged reads of safety and privacy records are audited, not only writes.

## 19.4 Secrets, keys and cryptography

- Secrets are stored in a managed secret system, never source code, APK, container image or CI log.

- Production services use workload identities or short-lived credentials where supported.

- TLS is mandatory for all service and client communication; obsolete protocols and weak cipher suites are disabled.

- Database, object storage and backups are encrypted at rest using managed keys.

- Key ownership, rotation, emergency revocation and access review are documented.

- Application-level media E2EE uses ephemeral room keys delivered only to authenticated participants; keys are not logged or retained after room termination.

## 19.5 Android hardening

- No cleartext traffic and no permissive network security configuration in release builds.

- Tokens and high-value local secrets use Android Keystore-backed protection; ordinary sensitive data is minimised locally.

- Exported components, deep links, intents, PendingIntents and file providers use explicit restrictions and validation.

- Release builds disable debug, use R8, remove diagnostic endpoints and redact logs.

- Play Integrity is a risk signal, not the sole basis for permanent sanction.

- Dependency and platform support policy blocks known-vulnerable or unsupported components.

## 19.6 Threat model

| **ID** | **Threat**              | **Attack**                                              | **Required controls**                                                                              |
|--------|-------------------------|---------------------------------------------------------|----------------------------------------------------------------------------------------------------|
| T-01   | Account takeover        | Stolen provider session or refresh token                | Passkeys/provider security, short access tokens, rotation, reuse detection, session UI and alerts. |
| T-02   | BOLA / IDOR             | Access another user’s profile, battle, report or export | Object-level authorisation, ownership tests, opaque IDs and negative security tests.               |
| T-03   | WebSocket forgery       | Submit commands for another battle or state             | Authenticated connection, battle binding, sequence, state validation and command IDs.              |
| T-04   | Early score disclosure  | Manipulate client or event flow to see first score      | Server-side concealment and payload tests; score values absent until BOTH_SCORES_LOCKED.           |
| T-05   | Strike disclosure       | Infer or retrieve live strike count                     | No active payload field, least-privilege data access, result-only projection and tests.            |
| T-06   | Duplicate experience    | Replay result or command                                | Unique constraints, idempotency and atomic finalisation.                                           |
| T-07   | Queue manipulation      | Double reservation or targeted pairing                  | Atomic leases, one queue/battle rule, revalidation and cooldowns.                                  |
| T-08   | Collusion/farming       | Repeated coordinated maximum scores or forced losses    | Pair limits, no forfeit experience, cluster analytics and award holds.                             |
| T-09   | Voice harassment        | Abusive private audio                                   | Mute/leave/report/block, adult-only access, moderation and repeat-offender controls.               |
| T-10   | Admin misuse            | Unauthorised access or content/action abuse             | RBAC, MFA, dual control, audited reads/writes and access review.                                   |
| T-11   | Data exfiltration       | Database, backup or log theft                           | Network isolation, encryption, least privilege, redaction and detection.                           |
| T-12   | Supply-chain compromise | Malicious dependency or CI artefact                     | Pinned dependencies, SCA, SBOM, signed artefacts, protected CI and provenance.                     |
| T-13   | DDoS                    | Exhaust API, WebSocket, SFU or TURN                     | Layered controls in Section 18 and incident runbook.                                               |
| T-14   | Malicious content       | Unsafe question or translation published                | Two-person content approval, safety classification, emergency suspension and audit.                |
| T-15   | Privacy inference       | Explanations or analytics reveal hidden traits          | Minimised explanation templates, no private metric labels and privacy review.                      |
| T-16   | Deletion failure        | Data persists in caches, indexes, vendors or restore    | Deletion orchestration, processor tracking, tombstones and restore tests.                          |

## 19.7 Secure SDLC and vulnerability management

- Threat modelling at design and material change.

- Peer review and CODEOWNERS for security-sensitive modules.

- SAST, dependency, secret, container and infrastructure scanning in CI.

- DAST and API security testing against staging.

- SBOM and signed build artefacts for every production release.

- Independent penetration test before public launch and after major architecture change.

- Critical vulnerabilities remediated before release; high vulnerabilities within 14 days unless a documented compensating control and risk acceptance exists.

- Security incident and credential-compromise exercises at least annually.

# 20. System and software architecture

<img src="Minduel_Knowledge_Base_V2.0_assets/media/image3.png" title="Minduel production container architecture showing Android app, administration portal, protected edge, Spring Boot modular monolith, PostgreSQL with pgvector, Redis, LiveKit and observability" style="width:6.61417in;height:2.08091in" alt="Minduel production container architecture showing Android app, administration portal, protected edge, Spring Boot modular monolith, PostgreSQL with pgvector, Redis, LiveKit and observability." />

*Figure 3 — Production container architecture*

## 20.1 Architectural style

The application backend is a modular monolith deployed as stateless instances. Domain modules have explicit APIs, own their tables and cannot bypass another module’s invariants. Redis coordinates ephemeral work; PostgreSQL stores durable truth. LiveKit is an independently scaled media plane. This design minimises distributed transaction complexity while retaining clear extraction boundaries.

## 20.2 Domain modules

| **Module**     | **Owns**                                                                              |
|----------------|---------------------------------------------------------------------------------------|
| identity       | Accounts, providers, sessions, status, adult gate and authentication security.        |
| consent        | Policy versions, acceptance, optional consent, withdrawal and processing preferences. |
| profile        | Alias, avatar, optional fields, visibility, matching use and blocks.                  |
| assessment     | Item delivery, progress, responses, quality checks and vector generation.             |
| catalogue      | Competition, question, localisation, safety metadata, lifecycle and exposure history. |
| matchmaking    | Queues, candidate retrieval, pair score, reservations and match acceptance.           |
| recommendation | Pair centroid, competition ranking, diversity and question selection.                 |
| battle         | Authoritative state machine, timers, replay, reconnect and termination.               |
| peer-scoring   | Scores, reveal, fairness responses, strikes, result calculation and progression.      |
| safety         | Reports, block enforcement, risk signals, moderation actions and appeals.             |
| notification   | Push tokens, preferences and safe message dispatch.                                   |
| administration | RBAC-backed content, configuration, privacy and operational APIs.                     |
| analytics      | Minimised event ingestion, aggregation and experiment assignment.                     |
| audit          | Privileged and material domain audit events; tamper-evident storage interface.        |

## 20.3 Source-of-truth ownership

| **Data/state**              | **Authoritative owner**                                                        |
|-----------------------------|--------------------------------------------------------------------------------|
| Account and consent         | PostgreSQL identity/consent modules.                                           |
| Affinity Vector             | PostgreSQL assessment module; pgvector index is a derived retrieval structure. |
| Queue presence              | Redis with TTL; durable match audit in PostgreSQL.                             |
| Reservation                 | Redis lease plus durable match record; battle creation finalises ownership.    |
| Battle state                | PostgreSQL state/event history with in-memory/Redis acceleration.              |
| Peer scores and strikes     | PostgreSQL peer-scoring module.                                                |
| Final result and experience | PostgreSQL transaction; never Redis-only.                                      |
| Media state                 | LiveKit is authoritative for media connectivity, not product result.           |
| Content lifecycle           | PostgreSQL catalogue module.                                                   |
| Moderation actions          | PostgreSQL safety module and audit store.                                      |

## 20.4 Reliability patterns

- Transactional outbox for reliable event publication after durable writes.

- Idempotency keys and unique constraints for all state-changing commands.

- Optimistic locking or expected version for battles and mutable content.

- Bounded retries with jitter; no infinite retry loop.

- Dead-letter handling with operator visibility and safe replay.

- Bulkheads for identity, notification, analytics and administrative workloads.

- Graceful shutdown drains HTTP/WebSocket work and does not corrupt active battles.

# 21. Android application architecture

## 21.1 Production architecture

- Single Activity with Compose and current stable Navigation 3 or approved stable equivalent.

- Unidirectional data flow: immutable UI state, user actions into ViewModel/use cases and state rendered by composables.

- Data layer exposes repositories; composables never call network or database sources directly.

- Domain layer contains assessment, matching explanation, battle projection and validation use cases.

- Coroutines and Flow are lifecycle-aware; no global unstructured coroutine scope.

- Hilt provides dependency injection; build variants replace real services with fakes for tests.

## 21.2 Recommended modules

| **Module**          | **Responsibility**                                                     |
|---------------------|------------------------------------------------------------------------|
| :app                | Application entry, navigation graph, theme and dependency assembly.    |
| :core:model         | Shared immutable models and identifiers.                               |
| :core:network       | REST client, authentication, error mapping and safe logging.           |
| :core:realtime      | WebSocket session, sequence handling, reconnect and snapshot recovery. |
| :core:media         | LiveKit integration, audio route, microphone and call lifecycle.       |
| :core:database      | Room entities limited to local cache/history where required.           |
| :core:datastore     | Preferences, language, accessibility and non-secret settings.          |
| :core:security      | Keystore wrappers, session security and integrity signals.             |
| :core:designsystem  | Tokens and reusable Compose components.                                |
| :feature:auth       | Authentication, policies and account recovery.                         |
| :feature:assessment | Assessment flow, persistence and result.                               |
| :feature:discovery  | Canvas, list, search and competition detail.                           |
| :feature:matching   | Queue, match acceptance and competition negotiation.                   |
| :feature:battle     | Battle UI projection, score/fairness input, reconnect and result.      |
| :feature:profile    | Profile, history, privacy, sessions and settings.                      |

## 21.3 Local persistence

- Access tokens remain memory-resident where possible; refresh credentials use platform-protected storage or backend-managed credential flow.

- DataStore stores language, accessibility and non-sensitive preferences.

- Room stores assessment draft, selected catalogue cache and minimised recent history needed for offline presentation.

- Private vectors, report notes and full moderation data are not persisted in ordinary local storage.

- Process death restores active battle only from server snapshot and safe local battle identifier, not client-computed state.

## 21.4 Realtime client

- Exactly one authenticated WebSocket session per active app session unless a documented multi-window case is supported.

- Client tracks last acknowledged sequence and rejects duplicate or stale events.

- State-changing commands include clientCommandId and expected battle state/version.

- Reconnect uses exponential backoff with jitter and stops when account/battle is no longer eligible.

- UI never invents progression, score reveal or strike data during offline/reconnect states.

## 21.5 Academic build flavour

The academic flavour may include LauncherActivity, AuthActivity, AssessmentActivity, MainActivity and BattleActivity as lifecycle-isolated wrappers. These wrappers reuse the production feature modules and contain no business logic. The commercial production flavour remains single-activity.

# 22. Backend, API and real-time contracts

## 22.1 Backend stack and conventions

- Java 25 LTS, Spring Boot 4.1.x, Spring Security, Bean Validation, Spring Data JPA and Flyway.

- OpenAPI-first REST contracts with generated or verified client models.

- JSON uses lowerCamelCase, UTF-8 and strict unknown-field policy for security-sensitive commands.

- All timestamps are UTC RFC3339; server time is authoritative.

- Errors use application/problem+json or an equivalent stable problem schema.

- Every request has correlation ID; every state-changing request supports idempotency where retry is possible.

## 22.2 REST API surface

| **Method** | **Path**                          | **Purpose**                                                    |
|------------|-----------------------------------|----------------------------------------------------------------|
| POST       | /v1/auth/provider                 | Exchange validated provider assertion for Minduel session.     |
| POST       | /v1/auth/magic-link               | Request approved email magic link without account enumeration. |
| POST       | /v1/auth/refresh                  | Rotate refresh session.                                        |
| DELETE     | /v1/sessions/{id}                 | Terminate a device session.                                    |
| GET        | /v1/policies                      | Retrieve active policy versions.                               |
| POST       | /v1/consents                      | Accept or withdraw supported consent.                          |
| GET/PATCH  | /v1/profile                       | Read or update own public/optional profile and controls.       |
| POST       | /v1/blocks                        | Block a participant from an authorised context.                |
| DELETE     | /v1/blocks/{id}                   | Deliberately remove an existing block.                         |
| GET        | /v1/assessment/current            | Retrieve active assessment metadata and progress.              |
| PUT        | /v1/assessment/responses/{itemId} | Save one response idempotently.                                |
| POST       | /v1/assessment/complete           | Validate completion and generate vector.                       |
| GET        | /v1/affinity/summary              | Retrieve own non-diagnostic summary.                           |
| GET        | /v1/competitions                  | Search/list active competitions.                               |
| GET        | /v1/competitions/{id}             | Retrieve an active competition version.                        |
| POST       | /v1/queues/random                 | Join random queue.                                             |
| POST       | /v1/queues/competition            | Join exact competition queue.                                  |
| DELETE     | /v1/queues/current                | Cancel own queue membership.                                   |
| POST       | /v1/matches/{id}/accept           | Accept or decline reserved match.                              |
| POST       | /v1/battles/{id}/media-grant      | Obtain short-lived LiveKit grant.                              |
| GET        | /v1/battles/{id}/snapshot         | Retrieve authorised authoritative snapshot.                    |
| GET        | /v1/history                       | Retrieve minimised own history.                                |
| POST       | /v1/reports                       | Submit report with safe context.                               |
| GET        | /v1/privacy/export                | Request or retrieve export status.                             |
| POST       | /v1/privacy/deletion              | Initiate deletion.                                             |
| GET        | /v1/notifications/preferences     | Read notification preferences.                                 |
| PATCH      | /v1/notifications/preferences     | Update notification preferences.                               |

## 22.3 WebSocket envelope

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>{<br />
"schemaVersion": 1,<br />
"eventId": "uuid",<br />
"type": "SCORES_REVEALED",<br />
"battleId": "uuid",<br />
"sequence": 42,<br />
"serverTime": "2026-07-18T10:00:00Z",<br />
"correlationId": "uuid",<br />
"payload": { ... }<br />
}</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

## 22.4 Client commands

| **Command**              | **Meaning**                                                |
|--------------------------|------------------------------------------------------------|
| MATCH_ACCEPT             | Accept or decline a reservation within lease.              |
| COMPETITION_VOTE         | Submit competition choice during random-match negotiation. |
| ANSWER_STARTED           | Indicate beginning of the active answer turn.              |
| ANSWER_COMPLETED         | Complete the active answer turn.                           |
| SUBMIT_PEER_SCORE        | Submit integer score for the opponent answer.              |
| SUBMIT_FAIRNESS_RESPONSE | Submit FAIR or UNFAIR for the received score.              |
| DISCUSSION_READY         | Indicate readiness to end discussion when applicable.      |
| NEXT_ROUND_READY         | Indicate readiness for next round.                         |
| LEAVE_BATTLE             | Leave with reason category.                                |
| HEARTBEAT                | Maintain authorised session presence.                      |
| ACK                      | Acknowledge processed server sequence.                     |

## 22.5 Server events

| **Event**                  | **Meaning**                                                                        |
|----------------------------|------------------------------------------------------------------------------------|
| QUEUE_JOINED               | Queue membership accepted.                                                         |
| MATCH_FOUND                | Atomic reservation created; contains safe acceptance data.                         |
| MATCH_RELEASED             | Reservation declined, expired or invalidated.                                      |
| MEDIA_GRANT_READY          | Short-lived media connection data available.                                       |
| COMPETITION_OPTIONS        | Four or fewer safe options for random mode.                                        |
| COMPETITION_SELECTED       | Common competition chosen.                                                         |
| ROUND_STARTED              | Round number, question version and speaker order.                                  |
| ANSWER_TURN_STARTED        | Authoritative speaker and timer.                                                   |
| ANSWER_COMPLETED           | Answer turn complete; no score value.                                              |
| PEER_SCORE_ACCEPTED        | Own submitted score accepted; does not reveal received score.                      |
| BOTH_SCORES_LOCKED         | Both scores exist; transition to reveal.                                           |
| SCORES_REVEALED            | Contains only each recipient’s own received score and approved public round state. |
| FAIRNESS_RESPONSE_ACCEPTED | Own fairness response accepted; no strike count.                                   |
| ROUND_DISCUSSION_STARTED   | Unscored discussion active.                                                        |
| ROUND_COMPLETED            | Round closed; next-round readiness state.                                          |
| STATE_SNAPSHOT             | Authoritative reconnect projection.                                                |
| BATTLE_RESULT_READY        | Final result including both strike totals.                                         |
| EXPERIENCE_UPDATED         | Authoritative own progression update.                                              |
| BATTLE_TERMINATED          | Cancellation, forfeit, safety or system termination.                               |

## 22.6 Error model

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>{<br />
"type": "https://errors.minduel.example/score-out-of-range",<br />
"title": "Invalid score",<br />
"status": 400,<br />
"code": "SCORE_OUT_OF_RANGE",<br />
"correlationId": "uuid",<br />
"retryable": false<br />
}</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

- Do not return stack traces, SQL details, provider secrets, token contents, internal IPs or anti-abuse thresholds.

- Authentication errors avoid account enumeration.

- State-conflict responses include safe current state/version so the client can resynchronise.

- Rate-limit responses include a coarse retry-after value when safe.

# 23. Data model and database integrity

## 23.1 Principal tables

| **Table/domain**                                             | **Purpose**                                                  |
|--------------------------------------------------------------|--------------------------------------------------------------|
| account                                                      | Private account, status, created/deleted timestamps.         |
| identity_provider                                            | Provider subject and verified claims.                        |
| session                                                      | Rotating session family and device metadata.                 |
| policy_document / consent_record                             | Versioned policies and acceptance/withdrawal.                |
| participant_profile / profile_setting                        | Alias, avatar, optional values, visibility and matching use. |
| block_edge                                                   | Directional block and lifecycle.                             |
| assessment_version / assessment_item / item_weight           | Controlled assessment content and 100×32 weights.            |
| assessment_response                                          | Raw response under retention policy.                         |
| affinity_vector                                              | 32 values, 32 confidence values, versions and quality flags. |
| competition / competition_version / competition_localisation | Catalogue identity and versioned language data.              |
| competition_vector                                           | Exactly 32 values for a competition version.                 |
| question / question_version / question_localisation          | Versioned prompt and guidance.                               |
| question_affinity_target                                     | Exactly 32 values or approved neutral target.                |
| question_exposure                                            | Recent participant exposure used for selection.              |
| match_reservation                                            | Reserved pair, lease, algorithm and decision.                |
| battle / battle_participant                                  | Battle identity, state, sequence and participant seat.       |
| battle_round                                                 | Question version, order, timers and completion.              |
| peer_score                                                   | Scorer, recipient, integer score, command and reveal status. |
| fairness_response                                            | FAIR, UNFAIR or NO_RESPONSE and strike_generated.            |
| battle_result                                                | Raw, strikes, penalty, adjusted, result and rule version.    |
| participant_progression                                      | Total experience and version.                                |
| report / moderation_action / appeal                          | Safety case lifecycle and decisions.                         |
| device / push_token                                          | Notification delivery and security metadata.                 |
| feature_flag / runtime_configuration                         | Versioned operational controls.                              |
| audit_event / outbox_event                                   | Privileged audit and reliable publication.                   |

## 23.2 Critical constraints

- Unique active queue/reservation/battle constraint per account, enforced through transactions and database/Redis coordination.

- Exactly two participant seats for a started battle.

- Unique battle round number per battle and exactly one selected question version per round.

- Unique peer score on (battle_id, round_no, scorer_participant_id).

- Check constraint score between 0 and 10 and integer type.

- Unique fairness response per received score.

- Strike-generated value derived and immutable after acceptance.

- Unique result and experience-award record per battle participant.

- Total experience check between 0.00 and 1000.00.

- Content and algorithm version foreign keys are non-null for finalised records.

- Optimistic version columns on battle, moderation case and mutable content drafts.

## 23.3 Transaction boundaries

| **Operation**       | **Atomic requirements**                                                                                             |
|---------------------|---------------------------------------------------------------------------------------------------------------------|
| Queue reservation   | Revalidate both users, remove queue entries, create lease and durable match record without double pairing.          |
| Score submission    | Validate state and uniqueness, insert score and transition state if both locked.                                    |
| Fairness response   | Insert final response and strike result once.                                                                       |
| Round completion    | Close fairness/discussion/readiness state and advance exactly once.                                                 |
| Battle finalisation | Calculate both totals and result, persist immutable result, award winner experience once and publish outbox events. |
| Block               | Persist block and invalidate any non-started candidate pairing atomically where possible.                           |
| Content activation  | Verify approval, localisation, safety and question minimum before changing active version.                          |

## 23.4 Redis key policy

| **Key family**                    | **Use**                                 | **TTL / bound**                                 |
|-----------------------------------|-----------------------------------------|-------------------------------------------------|
| queue:{partition}                 | Ordered waiting membership              | Heartbeat-based TTL and bounded partition size. |
| presence:{account}                | Current app/queue/battle presence       | Short TTL renewed by heartbeat.                 |
| reservation:{match}               | Two-user acceptance lease               | 20 seconds plus small cleanup window.           |
| ratelimit:{scope}:{key}           | Distributed token bucket/sliding window | Window-specific TTL.                            |
| battlecache:{battle}              | Optional hot snapshot acceleration      | Short TTL; never sole durable source.           |
| idempotency:{principal}:{command} | Accepted command result                 | At least battle lifetime plus replay window.    |

# 24. Real-time audio and media architecture

## 24.1 Protocol and topology

LiveKit/WebRTC carries real-time mono voice. The application backend issues short-lived, room-scoped participant grants after match acceptance. UDP is preferred; TURN/UDP and TURN/TLS provide fallback. Media scales independently from application APIs.

## 24.2 Audio requirements

- Opus mono voice profile, echo cancellation, noise suppression and automatic gain control.

- Visible microphone state and immediate mute acknowledgement.

- Speaker, earpiece, wired headset and Bluetooth routing with route-change recovery.

- Audio focus handling for calls, alarms and other system interruptions.

- No silent background microphone activation.

- No default recording, server mixing or answer-segment upload.

- Packet loss, jitter, RTT and candidate type may be measured; audio content is not telemetry.

## 24.3 Media grants

- Grant is bound to account, battle, participant seat, room and expiry.

- Grant lifetime is no more than 5 minutes for initial join and cannot authorise another room.

- Reconnect grants are reissued only while the participant remains eligible for the battle.

- A banned, blocked-from-service or deleted account cannot obtain a grant.

## 24.4 Application-level E2EE

Commercial production requires application-level end-to-end media encryption unless a formal ADR approves an alternative. Each battle receives an ephemeral key envelope after both authenticated participants are bound to the battle. Keys are delivered over the authenticated application channel, held only in memory, rotated on participant replacement (not supported in Version 1) and destroyed after battle termination. The SFU forwards encrypted media and does not possess plaintext keys.

## 24.5 Connection and recovery

> 1\. Create or reserve battle and issue media grants.
>
> 2\. Connect WebSocket and establish authoritative battle projection.
>
> 3\. Join LiveKit room and confirm microphone/route state.
>
> 4\. Do not start round timer until both media participants and control clients are ready.
>
> 5\. On connectivity loss, keep battle state on server and enter 60-second grace.
>
> 6\. Reconnect control, retrieve snapshot, then reconnect media.
>
> 7\. After grace expiry, apply Version 1 no-experience forfeit/cancellation rules.

# 25. Administration, moderation and privacy operations portal

## 25.1 Roles

| **Role**              | **Permissions boundary**                                                                   |
|-----------------------|--------------------------------------------------------------------------------------------|
| Content Editor        | Create drafts and localisations; cannot approve own final content.                         |
| Content Reviewer      | Review bilingual equivalence, safety and product quality; can approve when independent.    |
| Moderator             | Review reports and apply permitted actions.                                                |
| Trust and Safety Lead | Configure policy reason codes, severe escalation and appeal rules.                         |
| Privacy Operator      | Process verified rights requests and retention exceptions.                                 |
| Support Agent         | Resolve account/technical issues with no vector or restricted safety access.               |
| System Administrator  | Manage infrastructure-related configuration and access, not ordinary moderation decisions. |
| Security Auditor      | Read security and privileged audit evidence without editing product data.                  |

## 25.2 Portal capabilities

- Competition and question lifecycle, localisation, vector and scoring-guidance management.

- Two-person approval, version diff, source/licence record and emergency suspension.

- Report queue, case details, action, appeal and repeat-offender view.

- Privacy export/deletion queue and processor completion tracking.

- Feature flags, kill switches, configuration version and change approvals.

- Operational dashboards, audit search and access review support.

## 25.3 Portal security

- Separate origin and authentication policy from participant APIs.

- Mandatory phishing-resistant MFA for privileged users where available.

- Short sessions, inactivity timeout, step-up for high-risk actions and IP/device risk controls.

- CSRF, XSS, BOLA, mass-assignment and export controls verified to ASVS requirements.

- All privileged reads and writes produce immutable audit events with actor, purpose, object and outcome.

- Production access is periodically reviewed and promptly revoked on role change.

# 26. Notifications and communications

- Firebase Cloud Messaging is used for match-found, required-update, account-security, moderation and operational messages.

- Push tokens are encrypted or protected as personal data, rotated and deleted when invalid or the session ends.

- Lock-screen text is generic and never contains vectors, strikes, report notes, content boundaries or sensitive opponent data.

- Marketing communication is disabled by default and requires separate consent where applicable.

- Deep links are allow-listed and reauthorised after app open; a notification never grants access by itself.

- Repeated or duplicate notifications are suppressed through event identifiers and idempotent dispatch.

# 27. Deployment, infrastructure and DevOps

## 27.1 Environment model

| **Environment** | **Purpose**                                                    | **Data policy**                                  | **Deployment rule**                                                     |
|-----------------|----------------------------------------------------------------|--------------------------------------------------|-------------------------------------------------------------------------|
| Local           | Developer workflow and deterministic integration testing       | Synthetic data only                              | Docker Compose; no production credentials                               |
| CI              | Automated builds, scans and tests                              | Ephemeral synthetic fixtures                     | Destroyed after pipeline completion                                     |
| Development     | Shared engineering integration                                 | Synthetic or explicitly approved test data       | Automatic deployment from protected development branch                  |
| Staging         | Production-like validation, security and performance rehearsal | Synthetic or irreversibly anonymised data        | Same topology, configuration schema and release artefacts as production |
| Production      | Commercial service                                             | Production personal data under approved controls | Approval-gated, signed and auditable deployment                         |

## 27.2 Production topology

<img src="Minduel_Knowledge_Base_V2.0_assets/media/image4.png" title="Minduel production deployment diagram showing protected edge, application services, private data tier, LiveKit and TURN media tier, observability, backup and external providers" style="width:6.5748in;height:4.94504in" alt="Minduel production deployment diagram showing protected edge, application services, private data tier, LiveKit and TURN media tier, observability, backup and external providers." />

*Figure 4. Production deployment baseline: protected edge, independently scalable application and media planes, private stateful services and controlled administration.*

- A managed DNS and edge provider terminates public traffic, provides volumetric DDoS absorption, WAF controls, TLS policy and origin shielding.

- Application API and WebSocket workloads run on at least two fault-domain-separated instances behind a load balancer.

- PostgreSQL runs privately with high availability, encrypted storage, point-in-time recovery and tested backups.

- Redis runs privately with authentication, encryption in transit, memory limits, eviction policy appropriate to ephemeral data and no role as the durable result store.

- LiveKit and TURN are deployed in the approved region and scale independently of the application backend.

- The administration portal uses a separate origin, identity policy and access boundary.

- No database, Redis, internal metrics or administration endpoint is directly exposed to the public Internet.

## 27.3 Infrastructure as code

- All persistent production infrastructure MUST be represented by reviewed infrastructure-as-code modules.

- State files MUST be encrypted, access-controlled, backed up and separated by environment.

- Manual console changes are emergency-only and MUST be reconciled into code within one business day.

- Policies as code MUST reject public databases, unrestricted security groups, unencrypted storage, mutable container tags and missing backups.

- Infrastructure plans are reviewed before apply; production apply requires protected-environment approval.

## 27.4 Container requirements

- Use multi-stage builds, minimal supported runtime images, immutable images and a non-root runtime user.

- Pin base images by digest for release builds and rebuild regularly for security updates.

- Declare health, readiness and startup probes; readiness MUST not pass before migrations and required dependencies are ready.

- Set CPU, memory, process and file-descriptor limits; prevent privilege escalation and remove unnecessary Linux capabilities.

- Write application logs to standard output in structured form; do not write secrets or personal data to container layers.

## 27.5 Configuration and secrets

- Configuration has a typed schema, defaults, validation and version. Unknown production configuration keys fail deployment.

- Secrets are stored in a managed secrets service and injected at runtime, never committed to Git, bundled in the APK or printed by CI.

- Database, Redis, LiveKit, signing and third-party credentials have owners, rotation intervals and emergency rotation procedures.

- Feature flags are typed, environment-scoped, audited and safe by default. Safety, privacy and access-control checks cannot be disabled by ordinary experimentation flags.

## 27.6 Database migrations

> 1\. Every schema change is implemented as a reviewed Flyway migration.
>
> 2\. Expand-and-contract techniques preserve compatibility during rolling deployment.
>
> 3\. Destructive changes require a verified backup, restore rehearsal, data-retention review and explicit approval.
>
> 4\. Migrations run once under a controlled identity; ordinary application instances do not race to perform them.
>
> 5\. Staging rehearses migrations against production-scale representative data and records duration and lock impact.

# 28. CI/CD, release engineering and software supply chain

## 28.1 Pipeline stages

| **Stage**                            | **Required outcome**                                                                                      |
|--------------------------------------|-----------------------------------------------------------------------------------------------------------|
| 1\. Source validation                | Commit signature/policy, secret scan, licence-header and repository hygiene checks                        |
| 2\. Compile and static analysis      | Kotlin/Java/TypeScript compile, lint, detekt, SpotBugs or equivalent, Android lint and architecture tests |
| 3\. Unit and property tests          | Domain, vector, matchmaking, battle, scoring, progression, validation and policy tests                    |
| 4\. Integration and contract tests   | PostgreSQL, Redis, REST, WebSocket, LiveKit token and migration tests using disposable environments       |
| 5\. Security and dependency analysis | SAST, SCA, container scan, infrastructure scan, SBOM, malicious-package and licence checks                |
| 6\. Package                          | Signed Android bundle, immutable backend/admin images and provenance attestations                         |
| 7\. Deploy development               | Automatic deployment and smoke tests                                                                      |
| 8\. Promote staging                  | Approval, production-like migration, E2E, accessibility, performance and DAST                             |
| 9\. Promote production               | Go/no-go approval, staged rollout, smoke tests and automated rollback signals                             |

## 28.2 Branch and review controls

- The default branch is protected; direct pushes and force-pushes are prohibited.

- At least one qualified reviewer is required for ordinary changes and two for authentication, authorisation, scoring, progression, privacy, infrastructure and moderation policy.

- CODEOWNERS protects sensitive modules and deployment configuration.

- All required checks must pass; bypass is restricted, time-limited and audited.

- Generated files, lockfiles and dependency changes receive the same review as source code.

## 28.3 Artefact integrity

- Release artefacts are generated once and promoted unchanged across environments.

- Container images use immutable digests. Android releases use protected Play App Signing and controlled upload keys.

- Each release includes an SBOM, dependency inventory, build provenance, scan results, test evidence and change record.

- Critical dependencies are monitored for vulnerability and end-of-support notices.

- Emergency patches follow the same security checks unless an incident commander documents a narrower, compensating process.

## 28.4 Deployment strategy

The application backend uses rolling or blue-green deployment with backward-compatible API/event schemas. Android client compatibility is maintained for the supported minimum version. Live battles are not terminated by an ordinary application deployment; state is externalised and reconstructable. A canary or staged production percentage is used before full rollout.

## 28.5 Rollback

- Rollback criteria include elevated error rate, battle divergence, authentication failure, media join regression, privacy failure, moderation outage or unexpected experience awards.

- Application rollback does not automatically reverse irreversible database migrations; compensating migrations are prepared where necessary.

- Feature flags and kill switches provide a faster containment path for isolated features.

- Every production rollback is recorded and followed by a root-cause review.

# 29. Observability, service management and incident response

## 29.1 Telemetry principles

- Telemetry is necessary for reliability and safety but is minimised, access-controlled and retention-limited.

- Every request, queue reservation, match and battle has a correlation identifier; user-facing identifiers are not used as log keys when a pseudonymous technical identifier suffices.

- Logs exclude access tokens, refresh tokens, private vectors, exact assessment answers, report narratives and audio content.

- Metrics are aggregated unless an account-level security investigation is authorised and documented.

- Tracing samples are configured to avoid sensitive payload capture.

## 29.2 Required dashboards

| **Dashboard**     | **Core measures**                                                                                                         |
|-------------------|---------------------------------------------------------------------------------------------------------------------------|
| Application       | Availability, request rate, p50/p95/p99 latency, status codes, saturation, JVM health and dependency errors               |
| Matchmaking       | Queue size/age, candidate count, algorithm latency, reservations, expiry, acceptance and starvation                       |
| Battle integrity  | Active battles, state duration, invalid transitions, sequence gaps, reconnects, cancellations and finalisation failures   |
| Peer scoring      | Submission latency, timeout rate, score distribution, fairness response rate, strike distribution and duplicate rejection |
| Progression       | Awards, cap events, duplicate-award prevention, suspicious farming and reconciliation failures                            |
| Media             | Join time, connection success, packet loss, jitter, RTT, TURN percentage and disconnects                                  |
| Safety            | Reports, blocks, severe-case age, enforcement, appeals, backlog and repeat-offender signals                               |
| Privacy           | Export/deletion age, processor completion, retention-job success and access anomalies                                     |
| Business and cost | Active users, battle completion, satisfaction, cost per battle and regional capacity                                      |

## 29.3 Alert catalogue

| **Severity** | **Examples**                                                                                                                     | **Response objective**                                  |
|--------------|----------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------|
| SEV-1        | Widespread outage, authentication bypass, confirmed personal-data breach, battle-result corruption, strike leakage during battle | Immediate page; incident command within 15 minutes      |
| SEV-2        | Major regional degradation, elevated media failure, moderation unavailable, queue deadlock, abnormal duplicate-award attempts    | Page within 15 minutes; owner engaged within 30 minutes |
| SEV-3        | Partial degradation, growing backlog, non-critical dependency failure, isolated customer-impacting defect                        | Ticket and response within four business hours          |
| SEV-4        | Informational anomaly, capacity warning or low-risk defect                                                                       | Planned remediation                                     |

## 29.4 Incident process

> 1\. Detect and declare severity; assign incident commander, operations lead, communications lead and subject-matter owners.
>
> 2\. Contain through rollback, traffic control, kill switch, credential rotation, region isolation or temporary queue suspension.
>
> 3\. Preserve legally and operationally appropriate evidence without expanding personal-data collection.
>
> 4\. Communicate internally and externally according to status, legal and customer-notification procedures.
>
> 5\. Recover service and verify data integrity, queue state, battle state, moderation availability and privacy workflows.
>
> 6\. Perform a blameless post-incident review with root cause, contributing factors, actions, owners and due dates.

## 29.5 On-call and runbooks

- Commercial launch requires a named on-call rotation for application, media, database and safety escalation.

- Runbooks cover API outage, Redis loss, PostgreSQL failover, LiveKit/TURN failure, DDoS, credential leak, deletion failure, moderation backlog and bad release.

- Runbooks are tested through scheduled game days and updated after incidents.

- Operational access uses least privilege, MFA, time-bounded elevation and immutable audit records.

# 30. Performance, capacity and load engineering

## 30.1 Launch validation envelope

| **Planning envelope, not a business forecast:** The following envelope gives engineering a measurable release target. Product forecasts may raise or lower it through an approved capacity ADR, but production must be tested against an explicit envelope rather than an undefined “scalable” claim. |                                                                                                               |     |
|-------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|---------------------------------------------------------------------------------------------------------------|-----|
| **Dimension**                                                                                                                                                                                                                                                                                         | **Initial validation target**                                                                                 |     |
| Registered accounts                                                                                                                                                                                                                                                                                   | 1,000,000 records with representative indexes and history                                                     |     |
| Monthly active accounts                                                                                                                                                                                                                                                                               | 100,000                                                                                                       |     |
| Peak concurrently connected application clients                                                                                                                                                                                                                                                       | 20,000 WebSocket connections                                                                                  |     |
| Peak users waiting in queues                                                                                                                                                                                                                                                                          | 10,000 across partitions; one hot partition of 5,000                                                          |     |
| Peak concurrent battles                                                                                                                                                                                                                                                                               | 2,000 two-person battles                                                                                      |     |
| Match reservations                                                                                                                                                                                                                                                                                    | 500 successful or rejected reservation attempts per second during spike                                       |     |
| Battle control events                                                                                                                                                                                                                                                                                 | 2,000 events per second sustained, 5,000 per second burst                                                     |     |
| Catalogue                                                                                                                                                                                                                                                                                             | 1,000 competitions and at least 100,000 approved question/localisation records                                |     |
| Media                                                                                                                                                                                                                                                                                                 | 4,000 simultaneous participant audio publications plus TURN relay capacity based on measured relay percentage |     |

## 30.2 Latency and resource budgets

| **Operation**                | **Budget**                                                                              |
|------------------------------|-----------------------------------------------------------------------------------------|
| REST ordinary reads          | p95 \<= 300 ms; p99 \<= 800 ms in-region                                                |
| REST ordinary writes         | p95 \<= 500 ms; p99 \<= 1,200 ms                                                        |
| WebSocket event propagation  | p95 \<= 300 ms; p99 \<= 800 ms                                                          |
| Peer-score acknowledgement   | p95 \<= 500 ms; p99 \<= 1,000 ms                                                        |
| Battle result finalisation   | p95 \<= 1,000 ms; p99 \<= 2,500 ms                                                      |
| Matchmaking computation      | p95 \<= 500 ms after eligible set exists; p99 \<= 1,500 ms                              |
| Audio join                   | p95 \<= 3 seconds; p99 \<= 6 seconds on supported networks                              |
| Conversational one-way audio | p95 \< 250 ms in primary region                                                         |
| Android frame rendering      | At least 95% of frames within platform smoothness budget on supported reference devices |
| Production capacity headroom | Normal peak \<= 70% of tested sustainable bottleneck capacity                           |

## 30.3 Workload models

| **Scenario** | **Shape**                                                                                 | **Purpose**                                                    |
|--------------|-------------------------------------------------------------------------------------------|----------------------------------------------------------------|
| Baseline     | 60-minute steady load at forecast peak                                                    | Validate ordinary SLOs and resource levels                     |
| Ramp         | Increase from 10% to 100% over 30 minutes                                                 | Validate autoscaling and connection establishment              |
| Spike        | 10% to 150% in 60 seconds, hold 10 minutes                                                | Validate admission control, queue caps and recovery            |
| Stress       | Increase until one controlled limit is reached                                            | Identify bottleneck and safe rejection behaviour               |
| Soak         | 24 hours at 70% tested capacity; 72 hours before major launch                             | Detect leaks, queue drift, connection churn and storage growth |
| Chaos        | Dependency latency/failure, node loss, Redis failover, database failover, TURN-only media | Validate degraded modes and recovery                           |

## 30.4 Representative journey distribution

| **Journey**                           | **Share of virtual users** |
|---------------------------------------|----------------------------|
| Authenticated home/catalogue browsing | 30%                        |
| Random queue and matching             | 20%                        |
| Competition-specific queue            | 10%                        |
| Active battle control/WebSocket       | 30%                        |
| Profile/history/privacy operations    | 5%                         |
| Report/block/support operations       | 3%                         |
| Administration/content operations     | 2%                         |

## 30.5 Component-specific testing

- PostgreSQL: query plans, index selectivity, lock contention, pool saturation, migration duration, backup and failover under representative cardinality.

- Redis: queue operations, reservation scripts, expiration storms, memory pressure, failover and recovery without durable-result loss.

- WebSocket: connect/disconnect churn, event ordering, backpressure, slow consumers, sequence replay and per-connection limits.

- Matchmaking: exact scan and approximate retrieval at 100, 1,000, 10,000 and 100,000 synthetic eligible candidates.

- LiveKit/TURN: direct and relayed media, regional latency, packet loss, jitter, reconnection, node loss and bandwidth saturation.

- Android: startup, canvas rendering, memory, battery, thermal behaviour, process recreation and audio-device switching on low/mid/high reference devices.

## 30.6 Capacity and cost control

- Capacity plans are updated quarterly and before material catalogue, region or traffic changes.

- Autoscaling has minimums, maximums and scale-rate limits to prevent both outage and uncontrolled cost.

- Admission control rejects or defers work before stateful dependencies collapse.

- Cost per completed battle includes API, database, Redis, media, TURN egress, notifications, observability, support and moderation allocation.

- Safety or privacy controls are never disabled to meet a cost objective.

# 31. Enterprise-grade test strategy and quality gates

## 31.1 Test governance

- Every functional requirement, business rule, NFR, threat and legal control has one or more traceable tests or a documented manual evidence procedure.

- Tests are version-controlled, peer-reviewed and executed against reproducible data and environment definitions.

- A test result is not evidence unless it identifies build, configuration, data set, environment, timestamp and outcome.

- Flaky tests are defects. A release-blocking test may not be silently retried until green.

## 31.2 Coverage and quality thresholds

| **Measure**                                                                             | **Minimum release threshold**                                        |
|-----------------------------------------------------------------------------------------|----------------------------------------------------------------------|
| Line coverage - overall backend domain/application code                                 | 85%                                                                  |
| Branch coverage - overall backend domain/application code                               | 80%                                                                  |
| Branch coverage - battle, scoring, strike, result and progression modules               | 95%                                                                  |
| Branch coverage - authentication, authorisation, privacy deletion and queue reservation | 90%                                                                  |
| Android ViewModel/use-case/repository unit coverage                                     | 85% line and 80% branch                                              |
| Mutation score - core algorithms and result calculation                                 | \>= 75% killed mutations                                             |
| Requirement traceability                                                                | 100% of release-scope FR/BR/NFR items mapped                         |
| Critical security controls                                                              | 100% tested or independently verified                                |
| Known flaky rate in required suite                                                      | \< 0.5%; no flaky critical-path test                                 |
| Unresolved defects                                                                      | 0 critical; 0 high unless formally accepted by all release approvers |

## 31.3 Test layers

| **Layer**           | **Scope**                                                                                                       |
|---------------------|-----------------------------------------------------------------------------------------------------------------|
| Static              | Compiler, lint, architecture rules, SAST, secret scanning, dependency and infrastructure policy                 |
| Unit                | Pure domain rules, formulas, validators, mappers, state guards and permission decisions                         |
| Property-based      | Vector bounds, score bounds, idempotency, order independence where intended, invariants across generated inputs |
| Mutation            | Core result, strike, progression, queue reservation and authorisation logic                                     |
| Model/state-machine | Generated valid/invalid battle command sequences, replay and reconnect                                          |
| Integration         | Real PostgreSQL, pgvector, Redis, Flyway, outbox, FCM adapter and LiveKit grant adapter                         |
| Contract            | OpenAPI schemas, problem responses, WebSocket commands/events and backward compatibility                        |
| Android UI          | Compose semantics, navigation, permission, RTL, accessibility, process death and state restoration              |
| Two-client E2E      | Two Android clients through matching, audio, ten rounds, scores, fairness, strikes, result and history          |
| Security            | ASVS/MASVS control tests, DAST, mobile assessment, penetration test, abuse and authorisation matrices           |
| Performance         | Microbenchmarks, component load, integrated load, spike, stress, soak and regression                            |
| Resilience          | Chaos, dependency timeout, node loss, failover, backup restore and rollback                                     |
| Operational         | Alert, runbook, incident, deletion, export, moderator and support rehearsals                                    |

## 31.4 Mandatory battle and progression cases

> 1\. Scores 0 and 10 are accepted; negative, fractional and greater-than-10 values are rejected.
>
> 2\. Only the designated opponent can score an answer, once, in the current round and state.
>
> 3\. The first received score is not visible before the second score is locked.
>
> 4\. Both scores reveal in one authoritative transition and duplicate reveal is impossible.
>
> 5\. Fair creates no strike; Unfair creates exactly one strike against the scorer; timeout creates no strike.
>
> 6\. Strike totals never appear in any active-battle REST snapshot, WebSocket event, notification, log or client analytics event.
>
> 7\. Both final strike totals appear in the final result response.
>
> 8\. Three and four strikes create exactly one 10-point penalty.
>
> 9\. Five or more strikes create automatic loss and remain hidden until completion.
>
> 10\. Both participants with five or more strikes produce double disqualification.
>
> 11\. Adjusted score never falls below zero or above 100.
>
> 12\. Experience equals winner adjusted score x 0.01, is awarded once and is capped at 1000.
>
> 13\. Loss, tie, cancellation and double disqualification award no experience.
>
> 14\. Every title boundary, including exactly 1000, maps correctly in English and Arabic.

## 31.5 Input validation and fuzzing

- Generate malformed, boundary, oversized, deeply nested, duplicate, Unicode-confusable and out-of-state REST/WebSocket payloads.

- Fuzz parsers and identifiers and verify bounded resource usage, stable error codes and absence of stack traces.

- Test object-level and function-level authorisation with every role against every protected operation.

- Test SQL, NoSQL-like filter, template, path, URL, header and log injection attempts even where the selected framework normally escapes them.

## 31.6 Security verification

- Map controls to OWASP ASVS 5.0 and MASVS and record pass, fail, not applicable and evidence.

- Perform independent penetration testing before public launch and after material authentication, media, administration or infrastructure changes.

- Retest all critical/high findings and prevent release while a critical exploitable finding remains.

- Verify SBOM, provenance, signing, dependency policy and secret absence for the exact release artefacts.

## 31.7 Release test evidence

| **Evidence**                      | **Required content**                                                              |
|-----------------------------------|-----------------------------------------------------------------------------------|
| Master test report                | Scope, build, environment, requirement coverage, defects, exceptions and approval |
| Automated test report             | Suite-level and test-level outcomes, duration and failure artefacts               |
| Coverage report                   | Line, branch and mutation metrics by module                                       |
| Security report                   | Static/dynamic/mobile/penetration results and remediation                         |
| Performance report                | Workload, topology, data volume, p50/p95/p99, saturation and pass/fail            |
| Resilience report                 | Failure injected, expected behaviour, observed behaviour and recovery time        |
| Accessibility/localisation report | TalkBack, font scaling, RTL, contrast and bilingual review results                |
| Operational readiness report      | Runbooks, alerts, restore, rollback, incident and staffing evidence               |

# 32. Backup, disaster recovery and business continuity

## 32.1 Objectives

| **Service/data**              | **RPO**                            | **RTO**    | **Notes**                                                                                     |
|-------------------------------|------------------------------------|------------|-----------------------------------------------------------------------------------------------|
| PostgreSQL production data    | 15 minutes                         | 2 hours    | Point-in-time recovery and cross-fault-domain replica; exact objective validated by rehearsal |
| Redis ephemeral coordination  | Not applicable for durable history | 30 minutes | Queues may be reconstructed or users asked to rejoin; no final result depends solely on Redis |
| Application API/control plane | No durable loss                    | 30 minutes | Redeploy from signed artefacts and infrastructure as code                                     |
| LiveKit/TURN media            | Live audio may be interrupted      | 30 minutes | Reconnect or safely terminate active battles; no recording recovery required                  |
| Catalogue/assets              | 24 hours                           | 4 hours    | Version-controlled metadata plus encrypted object-store backup                                |
| Audit/security evidence       | 15 minutes                         | 4 hours    | Integrity and retention requirements apply                                                    |

## 32.2 Backup controls

- Backups are encrypted, access-controlled, geographically appropriate and protected from ordinary production deletion or ransomware credentials.

- Backup success alone is insufficient; restore tests verify consistency, migration compatibility and application usability.

- Retention follows the approved privacy and legal schedule, including eventual expiry of deleted-user data.

- Backup access and restore operations are audited.

## 32.3 Disaster scenarios

- Loss of an application zone or node.

- PostgreSQL primary failure or data corruption.

- Redis loss or expiration storm.

- Media node or TURN failure.

- Regional cloud outage.

- Credential compromise or malicious deployment.

- DDoS and upstream network failure.

- Critical third-party identity or notification outage.

- Moderator tooling unavailable during a safety incident.

## 32.4 Rehearsal cadence

Database restore is rehearsed at least quarterly; production rollback and incident command at least twice per year; regional/business-continuity exercise at least annually and before a major market launch. Findings become tracked corrective actions.

# 33. Analytics, experimentation and algorithm governance

## 33.1 Analytics taxonomy

- Product analytics uses documented event names, purpose, fields, lawful basis, retention and owner.

- Events are data-minimised and do not contain raw affinity vectors, assessment answers, report narratives, private profile fields or audio.

- Operational and security telemetry is separated from optional product analytics consent where required.

- Analytics identifiers are rotated or deleted with account deletion according to the approved design.

## 33.2 Core product measures

| **Area**               | **Measures**                                                                    |
|------------------------|---------------------------------------------------------------------------------|
| Acquisition/onboarding | Completion, consent, alias and assessment funnel                                |
| Assessment             | Completion time, quality flags, retake and confidence distribution              |
| Matching               | Wait, candidate count, acceptance, compatibility feedback and rematch avoidance |
| Competition            | Impression, selection, completion, report and question-quality signals          |
| Battle                 | Round completion, disconnect, early exit, readiness delay and satisfaction      |
| Safety                 | Block/report rate, severe incidents, enforcement, appeals and response time     |
| Progression            | Experience distribution, title progression, farming alerts and fairness         |

## 33.3 Experiment rules

- Every experiment has a hypothesis, owner, duration, sample-size rationale, success metric, guardrails and stop conditions.

- Experiments MUST NOT weaken age, blocking, report, moderation, privacy, authorisation or hard matchmaking eligibility rules.

- Affinity, matching and recommendation experiments are reviewed for fairness and proxy discrimination.

- Peer-scoring penalty and automatic-loss rules are not silently A/B tested; a material rule change requires versioning, disclosure and approval.

- Users are not placed into an experiment that creates materially different legal processing without appropriate notice or consent.

## 33.4 Algorithm change process

> 1\. Define proposed formula/configuration and expected benefit.
>
> 2\. Run offline simulation using minimised governed data and synthetic edge cases.
>
> 3\. Verify hard filters, fairness, safety, latency and explainability.
>
> 4\. Pilot behind a versioned feature flag with guardrails.
>
> 5\. Review outcomes and unintended effects.
>
> 6\. Approve, version and publish material user-facing changes.
>
> 7\. Retain the version used for historical matches and results.

# 34. Accessibility, bilingual quality and inclusive design

## 34.1 Accessibility baseline

- Core participant and administration journeys target WCAG 2.2 AA intent and applicable Android accessibility guidance.

- Interactive controls have at least 48 dp targets, meaningful labels, predictable focus and non-colour status cues.

- Text supports system font scaling without clipping, overlap or loss of action.

- TalkBack users can complete every critical workflow, including scoring, Fair/Unfair confirmation, report, block and result review.

- The competition canvas has an equivalent ordered list/search interface.

- Motion can be reduced and haptic/audio cues can be disabled independently.

## 34.2 Arabic and English quality

- All user-facing strings are externalised; no concatenated sentence fragments assume English word order.

- Arabic uses true RTL layout, mirrored navigation where appropriate and deliberately reviewed icons that should not mirror.

- Questions and assessment items are authored or professionally adapted in each language, not assumed equivalent through raw machine translation.

- Numerals, dates, times and percentages follow an approved locale policy and remain unambiguous in score/result contexts.

- Alias validation and abuse detection support Arabic script, diacritics, confusables and mixed-script review.

- Both title sets and all legal documents receive professional language review.

## 34.3 Accessibility release evidence

- Automated Compose accessibility checks and contrast checks.

- Manual TalkBack traversal on representative devices.

- Large-font and display-size testing.

- RTL screenshots and end-to-end Arabic testing.

- Keyboard and screen-reader testing for the administration portal.

- Documented exceptions with owner and remediation date; no critical-path blocker may remain.

# 35. Customer support, content operations and service policy

## 35.1 Support boundaries

- Support agents can resolve authentication, billing if introduced, device, queue and account issues without access to raw vectors or restricted moderation evidence.

- Safety reports are routed to trained moderators, not ordinary customer support.

- Privacy rights requests are routed to authorised privacy operators after identity verification.

- Support notes are minimised, access-controlled, retained under policy and never used as a hidden matching signal.

## 35.2 Service-level targets

| **Request type**             | **Initial response target**                              | **Resolution/escalation target**                            |
|------------------------------|----------------------------------------------------------|-------------------------------------------------------------|
| Critical safety threat       | Within 15 minutes when staffed emergency channel applies | Immediate Trust and Safety escalation                       |
| Account compromise           | Within 4 hours                                           | Containment within 24 hours where identity can be verified  |
| Ordinary technical support   | Within 1 business day                                    | Target 3 business days                                      |
| Billing/refund if applicable | Within 1 business day                                    | According to consumer law and payment-provider requirements |
| Privacy rights request       | Acknowledgement within legally approved operating target | Completion within applicable legal period                   |

## 35.3 Content operations

- A content calendar and ownership plan maintains sufficient approved questions per active competition and language.

- Reported, frequently abandoned or low-satisfaction questions are reviewed through a documented quality process.

- Content sources, licences and translators are recorded.

- Emergency suspension propagates to catalogue caches and prevents new battles while preserving historical version references.

- Cultural, safety, legal and bilingual review are required before activation.

# 36. Delivery roadmap from academic vertical slice to commercial production

| **Stage**                         | **Exit outcome**                                                                                |
|-----------------------------------|-------------------------------------------------------------------------------------------------|
| Stage 0 - Specification closure   | Approve this KB, ADRs, assessment content plan, legal scope and release ownership.              |
| Stage 1 - Engineering foundation  | Repository, CI, modular backend, Android shell, local Compose, PostgreSQL, Redis and LiveKit.   |
| Stage 2 - Identity and assessment | Authentication, consent, profile, 100-item assessment, vector generation and quality checks.    |
| Stage 3 - Catalogue and matching  | Content portal, competition canvas/list, queues, exact matching and four recommendations.       |
| Stage 4 - Battle vertical slice   | Two-device audio, authoritative state machine, ten rounds, reciprocal scoring and result.       |
| Stage 5 - Safety and privacy      | Report/block, moderation portal, export/deletion, retention, audit and incident controls.       |
| Stage 6 - Production hardening    | Security mapping, input validation, anti-spam, DDoS, performance, load, DR and observability.   |
| Stage 7 - Controlled pilots       | Internal alpha, bilingual closed beta, assessment/matching validation and moderation rehearsal. |
| Stage 8 - Commercial launch       | Legal/store approval, staged rollout, on-call, support and continuous review.                   |

## 36.1 University MVP

The academic submission is a production-shaped vertical slice, not a claim of full commercial operation. It demonstrates Android, several meaningful Activities for examination compliance, Compose UI, deterministic affinity calculation, random and competition-specific matching, real two-party audio, reciprocal peer scoring, concealed strikes, final result, safety actions, Docker Compose, tests and critical reflection.

## 36.2 MVP scope

- English and Arabic resources with one fully demonstrated language and a verified RTL path.

- Google or email authentication under the selected course-compatible setup.

- Thirty to 100 reviewed binary items; 100 only when content quality and schedule permit.

- Approximately 20 competitions and 100 to 300 reviewed questions.

- Exact in-memory/Redis candidate scanning rather than HNSW unless needed for demonstration.

- One regional self-hosted LiveKit environment in Docker Compose.

- Core report/block/mute/leave and reconnect flows.

## 36.3 Production-only additions

- Validated 100-item assessment content pack and pilot evidence.

- Professionally operated bilingual content and moderation systems.

- Production edge/DDoS, high availability, backups, DR, observability and on-call.

- Independent security testing and legal/privacy approval.

- Commercial support, app-store operations and staged rollout.

# 37. Process model, backlog governance and Definition of Done

## 37.1 Delivery model

Minduel uses iterative, risk-driven delivery. Sprints produce demonstrable vertical increments, but legal, security, privacy, safety and architecture work are first-class backlog items rather than postponed “non-functional” work. The Product Owner prioritises value; the technical, privacy and safety owners retain authority over their release gates.

## 37.2 Definition of Ready

- Requirement and user outcome are clear and traceable to this KB.

- Acceptance, security, privacy, accessibility, localisation and observability criteria are defined where applicable.

- Dependencies, data changes, API/event changes and migration impact are known.

- Test approach and required evidence are identified.

- Unresolved policy or architecture decisions are raised before implementation.

## 37.3 Definition of Done

- Code and content are reviewed by required owners and merged through protected workflow.

- Automated and manual acceptance tests pass and traceability is updated.

- Input validation, authorisation, errors, telemetry, accessibility and Arabic behaviour are implemented.

- Documentation, diagrams, contracts, migrations, runbooks and threat model are updated.

- No new critical/high defect or unaccepted security/privacy risk remains.

- The change is deployable, observable, reversible or safely migratable.

## 37.4 Backlog hierarchy

| **Level**          | **Purpose**                                                                 |
|--------------------|-----------------------------------------------------------------------------|
| Outcome/Epic       | Commercial or academic capability with measurable success and release owner |
| Feature            | User or operator capability spanning one or more components                 |
| Story/Requirement  | Traceable behaviour with acceptance criteria                                |
| Engineering task   | Implementation, test, documentation or operational work                     |
| Defect/Risk action | Correction linked to severity, owner and target release                     |

# 38. IU academic deliverables and oral project report

## 38.1 Required artefacts

> 1\. Written project concept approved by the tutor before implementation is presented as complete.
>
> 2\. GitHub repository with Android code, backend, Dockerfiles, Docker Compose, tests and documentation.
>
> 3\. Wireframes or high-fidelity designs and software architecture diagrams.
>
> 4\. Native Android application with several meaningful Activities while business logic remains outside them.
>
> 5\. Dockerised, documented and tested backend and real-time media environment.
>
> 6\. Demonstration on at least two devices or emulators.
>
> 7\. Test reports and evidence for mobile, backend, integration and end-to-end behaviour.
>
> 8\. Approximately 15-minute oral project report converted to PDF with repository link on the title slide.
>
> 9\. Critical reflection on objectives, process, results, limitations, positive/negative experiences and future work.

## 38.2 Demonstration sequence

> 1\. Language and authentication/consent.
>
> 2\. Assessment completion and deterministic 32-dimensional vector generation.
>
> 3\. Competition canvas/list and both matching modes.
>
> 4\. Four competition recommendations for random mode.
>
> 5\. Two-device audio and alternating answer order.
>
> 6\. Concealed reciprocal scores and simultaneous reveal.
>
> 7\. Fair/Unfair confirmation with hidden strikes during the battle.
>
> 8\. Final result revealing both strike totals, penalty, adjusted totals and experience.
>
> 9\. Mute, leave, report, block and reconnect.
>
> 10\. Docker Compose, database, tests and architecture evidence.

## 38.3 Presentation structure

| **Section**                            | **Suggested time** |
|----------------------------------------|--------------------|
| Title, context and problem             | 1 minute           |
| Objectives, users and requirements     | 2 minutes          |
| Process model and planning             | 1.5 minutes        |
| Architecture and algorithms            | 3 minutes          |
| UI and implementation demonstration    | 3.5 minutes        |
| Testing, results and security/safety   | 2 minutes          |
| Limitations, reflection and conclusion | 2 minutes          |

| **Academic integrity:** The report must distinguish implemented evidence from planned commercial capabilities. A production target may be discussed, but unimplemented controls, validated psychometrics and production SLOs must not be claimed as achieved. |
|---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|

# 39. Risk register, architecture decisions and unresolved commercial facts

## 39.1 Principal risks

| **ID** | **Risk**                                                | **Impact** | **Primary controls**                                                                        |
|--------|---------------------------------------------------------|------------|---------------------------------------------------------------------------------------------|
| R-001  | Peer-score retaliation or collusion                     | High       | Concealed locking, anomaly detection, human review and no live strike disclosure            |
| R-002  | Harassment in private audio                             | Critical   | Immediate leave/block/report, trained moderation, adult gate and abuse rehearsal            |
| R-003  | Affinity instrument does not predict good conversations | High       | Pilot validation, uncertainty, versioning and no diagnostic claim                           |
| R-004  | Low queue liquidity                                     | High       | Partition-aware supply monitoring, wait fairness, safe expansion and limited launch markets |
| R-005  | Real-time media quality                                 | High       | Regional deployment, TURN fallback, device/network testing and capacity headroom            |
| R-006  | Privacy or transfer non-compliance                      | Critical   | DPIA, data map, regional/provider review, contracts, rights and deletion tests              |
| R-007  | DDoS or cost exhaustion                                 | High       | Protected edge, quotas, admission control, kill switches and tested runbook                 |
| R-008  | Battle divergence or duplicate experience               | Critical   | Server authority, transactional finalisation, idempotency, invariants and reconciliation    |
| R-009  | Bilingual semantic inequivalence                        | High       | Independent authoring/review, pilot testing and content versioning                          |
| R-010  | Moderation capacity insufficient                        | Critical   | Staffing gate, SLA dashboards, backlog kill thresholds and controlled rollout               |
| R-011  | Supply-chain compromise                                 | High       | Pinned dependencies, SBOM, provenance, signing, scanning and isolated CI                    |
| R-012  | Commercial scope or cost exceeds capacity               | High       | Staged roadmap, measured cost per battle and explicit scope freeze                          |

## 39.2 Approved Version 2.0 ADR outcomes

| **ADR** | **Topic**           | **Decision**                                                                            |
|---------|---------------------|-----------------------------------------------------------------------------------------|
| ADR-001 | Scoring             | Reciprocal peer scoring; no AI/ASR scoring in Version 1                                 |
| ADR-002 | Strike visibility   | Hidden throughout battle; both totals disclosed only in final result                    |
| ADR-003 | Penalty             | One 10-point penalty at \>=3 strikes; automatic loss at \>=5                            |
| ADR-004 | Double threshold    | Both \>=5 produces double disqualification and no experience                            |
| ADR-005 | Progression         | Winner adjusted score x 0.01; cap 1000; ten titles                                      |
| ADR-006 | Backend             | Modular monolith until measured need justifies extraction                               |
| ADR-007 | Data                | PostgreSQL durable; Redis ephemeral; pgvector when scale justifies it                   |
| ADR-008 | Media               | LiveKit/WebRTC, regional production baseline, TURN fallback                             |
| ADR-009 | Recording           | No default recording and no answer upload for scoring                                   |
| ADR-010 | Production Android  | Single-activity Compose architecture; academic build may use required Activities        |
| ADR-011 | Launch age/language | 18+; English/Arabic hard-separated queues                                               |
| ADR-012 | E2EE                | Application-level media E2EE required for commercial launch unless formally re-approved |

## 39.3 Facts that cannot be finalised by a technical KB alone

The following are explicit release gates, not missing prose to invent: legal entity/controller identity, final launch countries, named providers and subprocessors, signed commercial contracts, actual moderation staffing, actual budget, production account identifiers, final legal advice, validated assessment data and measured capacity results. They MUST be completed in the controlled artefacts referenced by this KB before launch.

# 40. Commercial production release gates

| **Gate**                   | **Required evidence**                                                                                                          |
|----------------------------|--------------------------------------------------------------------------------------------------------------------------------|
| Specification              | This Version 2.0 and all release-scope ADRs approved; no obsolete AI-scoring requirement remains.                              |
| Implementation             | All release-scope FR/BR/NFR implemented and traced to code, configuration and tests.                                           |
| Assessment                 | Approved 100-item content/weight pack and bilingual pilot evidence meet the defined product-validity threshold.                |
| Safety                     | Moderation portal, staff, training, emergency escalation, report/block and abuse simulations operational.                      |
| Legal/privacy              | Controller identity, notices, terms, DPIA, transfer assessment, contracts, retention, rights and deletion approved and tested. |
| Security                   | ASVS/MASVS mapping, threat model, scans, independent penetration test and remediation accepted.                                |
| Reliability                | Backups, restore, failover, rollback, kill switches and incident rehearsal pass.                                               |
| Performance                | Release candidate passes the approved load envelope and SLO thresholds with \>=30% headroom.                                   |
| DDoS/abuse                 | Edge protection, quotas, rate limits, bot/spam/collusion controls and response runbooks tested.                                |
| Accessibility/localisation | Critical journeys pass English, Arabic RTL, TalkBack, font scaling and contrast review.                                        |
| Operations                 | Dashboards, alerts, on-call, support, status communication and vendor escalation operational.                                  |
| Store/release              | Current Play policies, data safety, UGC requirements, content rating, signing and staged rollout approved.                     |

| **No implied production claim:** Completion of this document does not prove that the codebase is production-ready. Production readiness is established only by implementation and objective evidence satisfying every applicable release gate. |
|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|

# Appendix A. Version 1 configuration defaults

| **Configuration**                 | **Default**                                           | **Status**                                         |
|-----------------------------------|-------------------------------------------------------|----------------------------------------------------|
| Battle rounds                     | 10                                                    | Normative                                          |
| Peer score range                  | Integer 0-10                                          | Normative                                          |
| Fairness timeout                  | 30 seconds                                            | Configurable; timeout creates no strike            |
| Answer turn                       | 90 seconds                                            | Configurable by competition within approved bounds |
| Peer-score entry                  | 30 seconds                                            | Configurable                                       |
| Discussion soft timer             | 120 seconds                                           | Mutual extension allowed                           |
| Next readiness                    | 30 seconds                                            | Then timeout policy                                |
| Disconnect grace                  | 60 seconds                                            | Configurable                                       |
| Three-strike threshold            | \>=3                                                  | One 10-point penalty                               |
| Automatic-loss threshold          | \>=5                                                  | Battle continues; hidden until result              |
| Experience formula                | adjusted winner score x 0.01                          | Normative                                          |
| Experience cap                    | 1000                                                  | Normative                                          |
| Assessment dimensions             | 32                                                    | Version 1                                          |
| Assessment items                  | 100 production target                                 | Controlled content pack                            |
| Match exact-scan threshold        | 10,000 eligible candidates                            | Revalidate by performance test                     |
| Initial compatibility threshold   | 0.62; relaxed by waiting policy to no lower than 0.48 | Configurable/versioned                             |
| Recommendation count              | 4 when available                                      | Normative product behaviour                        |
| Minimum questions per competition | 10 eligible; operationally more required for recency  | Activation gate                                    |

# Appendix B. Progression title catalogue

| **Experience** | **English title** | **Arabic title**                                         |
|----------------|-------------------|----------------------------------------------------------|
| 0-99.99        | Starter           | <span dir="rtl">مبتدئ</span>                             |
| 100-199.99     | Explorer          | <span dir="rtl">مستكشف</span>                            |
| 200-299.99     | Conversationalist | <span dir="rtl">محاور</span>                             |
| 300-399.99     | Challenger        | <span dir="rtl">متحدي</span>                             |
| 400-499.99     | Thinker           | <span dir="rtl">مفكر</span>                              |
| 500-599.99     | Strategist        | <span dir="rtl">استراتيجي</span>                         |
| 600-699.99     | Scholar           | <span dir="rtl">باحث</span>                              |
| 700-799.99     | Expert Player     | <span dir="rtl">لاعب</span> <span dir="rtl">خبير</span>  |
| 800-899.99     | Champion          | <span dir="rtl">بطل</span>                               |
| 900-1000       | Master Player     | <span dir="rtl">لاعب</span> <span dir="rtl">محترف</span> |

Arabic titles are product copy and MUST receive final professional review before launch. The title is derived from authoritative total experience; it is not an editable profile field.

# Appendix C. Standard error and rejection catalogue

| **Code**                   | **HTTP** | **Meaning**                                                     |
|----------------------------|----------|-----------------------------------------------------------------|
| AUTH_REQUIRED              | 401      | Authentication is required.                                     |
| ACCOUNT_NOT_ELIGIBLE       | 403      | Account status or required consent prevents the operation.      |
| OBJECT_FORBIDDEN           | 403      | Authenticated actor is not authorised for this object.          |
| VALIDATION_FAILED          | 400      | One or more input fields failed validation.                     |
| PAYLOAD_TOO_LARGE          | 413      | Payload exceeds the endpoint limit.                             |
| UNSUPPORTED_MEDIA_TYPE     | 415      | Content type is not supported.                                  |
| RATE_LIMITED               | 429      | Configured actor/action rate limit exceeded.                    |
| QUEUE_CONFLICT             | 409      | User already has an active queue or battle.                     |
| QUEUE_NOT_ELIGIBLE         | 409      | Hard queue requirements are not met.                            |
| MATCH_RESERVATION_EXPIRED  | 409      | Reservation is no longer active.                                |
| BATTLE_STATE_CONFLICT      | 409      | Command is invalid for the authoritative state.                 |
| STALE_SEQUENCE             | 409      | Client command or event sequence is stale.                      |
| DUPLICATE_COMMAND          | 200      | Original idempotent outcome is returned.                        |
| SCORE_OUT_OF_RANGE         | 400      | Peer score must be an integer from 0 through 10.                |
| SCORE_ALREADY_SUBMITTED    | 409      | The scorer has already scored this answer.                      |
| FAIRNESS_ALREADY_SUBMITTED | 409      | The fairness response is final.                                 |
| CONTENT_NOT_ACTIVE         | 409      | Requested competition/question version is not active.           |
| DEPENDENCY_UNAVAILABLE     | 503      | A required dependency is unavailable; retry policy is provided. |
| MAINTENANCE_MODE           | 503      | Operation is temporarily disabled.                              |

# Appendix D. Proposed retention schedule requiring legal approval

| **Data category**                      | **Proposed retention**                                                     | **Purpose/condition**                                          |
|----------------------------------------|----------------------------------------------------------------------------|----------------------------------------------------------------|
| Account identity and mandatory consent | Life of account + legally approved closure period                          | Authentication, contract and evidence                          |
| Refresh/session records                | Active lifetime + 90 days security history                                 | Security and session management                                |
| Public profile and preferences         | Life of account                                                            | Service delivery                                               |
| Raw assessment responses               | 90 days after vector generation unless earlier deletion/withdrawal applies | Correction, quality review and dispute; minimise in production |
| Derived current affinity vector        | Life of account or until superseded/deleted                                | Matching and recommendations                                   |
| Superseded vector metadata             | 24 months without exposing raw values where not needed                     | Algorithm audit and safety analysis                            |
| Battle/round/score/strike/result       | 24 months                                                                  | History, integrity, dispute, abuse and product quality         |
| Audio content                          | Not retained                                                               | No recording or scoring upload                                 |
| Reports/moderation cases               | 36 months after closure or longer legal hold                               | Safety, repeat abuse, appeals and legal obligations            |
| Operational application logs           | 30 days hot + 60 days restricted archive                                   | Reliability and security investigation                         |
| Security/privileged audit logs         | 12 months minimum, subject to legal review                                 | Security and accountability                                    |
| Analytics event detail                 | 13 months or shorter approved period                                       | Product analysis with minimisation                             |
| Backups                                | 35-day rolling plus approved long-term recovery points                     | Recovery; deleted data expires naturally                       |

# Appendix E. Traceability and controlled artefacts

| **Artefact**              | **Required identifier/linkage**                                             |
|---------------------------|-----------------------------------------------------------------------------|
| Product backlog           | FR/BR/NFR/security/privacy/safety IDs                                       |
| Source code               | Module ownership and issue/requirement reference in change history          |
| OpenAPI/WebSocket schemas | Contract version and requirement IDs                                        |
| Database migrations       | Schema owner, issue, privacy classification and rollback approach           |
| Test cases                | Requirement/control ID, environment and expected outcome                    |
| Threat model              | Threat ID, control, owner and test evidence                                 |
| DPIA/data inventory       | Processing purpose, field/table/event and retention                         |
| Release record            | Commit, artefact digests, configuration, migrations, evidence and approvals |
| Content versions          | Creator, reviewer, licence/source, localisation, safety and vector version  |

# Appendix F. Recommended repository structure

<table>
<colgroup>
<col style="width: 100%" />
</colgroup>
<thead>
<tr class="header">
<th>minduel/<br />
├── android/<br />
│ ├── app/<br />
│ ├── core/<br />
│ ├── feature-auth/<br />
│ ├── feature-assessment/<br />
│ ├── feature-catalogue/<br />
│ ├── feature-matchmaking/<br />
│ ├── feature-battle/<br />
│ ├── feature-profile/<br />
│ └── feature-safety/<br />
├── backend/<br />
│ ├── identity/<br />
│ ├── profile/<br />
│ ├── consent/<br />
│ ├── assessment/<br />
│ ├── catalogue/<br />
│ ├── matchmaking/<br />
│ ├── battle/<br />
│ ├── progression/<br />
│ ├── safety/<br />
│ ├── notification/<br />
│ ├── administration/<br />
│ └── application/<br />
├── admin-web/<br />
├── infrastructure/<br />
│ ├── compose/<br />
│ ├── modules/<br />
│ └── environments/<br />
├── contracts/<br />
│ ├── openapi/<br />
│ └── websocket/<br />
├── docs/<br />
│ ├── knowledge-base/<br />
│ ├── architecture/<br />
│ ├── adr/<br />
│ ├── security/<br />
│ ├── privacy/<br />
│ ├── safety/<br />
│ ├── operations/<br />
│ └── academic-evidence/<br />
└── tests/<br />
├── e2e/<br />
├── performance/<br />
├── security/<br />
└── resilience/</th>
</tr>
</thead>
<tbody>
</tbody>
</table>

# Appendix G. Authoritative references and standards

| **Reference**                                                  | **Location**                                                              |
|----------------------------------------------------------------|---------------------------------------------------------------------------|
| Android Developers - Guide to app architecture                 | https://developer.android.com/topic/architecture                          |
| Android Developers - Credential Manager                        | https://developer.android.com/identity/sign-in/credential-manager         |
| Android Developers - Build releases and Android Gradle plugin  | https://developer.android.com/build/releases/gradle-plugin                |
| Kotlin releases                                                | https://kotlinlang.org/docs/releases.html                                 |
| Spring Boot reference documentation                            | https://docs.spring.io/spring-boot/                                       |
| OpenJDK JDK 25                                                 | https://openjdk.org/projects/jdk/25/                                      |
| LiveKit documentation                                          | https://docs.livekit.io/                                                  |
| RFC 8252 - OAuth 2.0 for Native Apps                           | https://www.rfc-editor.org/rfc/rfc8252                                    |
| RFC 8826 - Security Considerations for WebRTC                  | https://www.rfc-editor.org/rfc/rfc8826                                    |
| OWASP ASVS                                                     | https://owasp.org/www-project-application-security-verification-standard/ |
| OWASP MASVS                                                    | https://mas.owasp.org/MASVS/                                              |
| OWASP Automated Threats                                        | https://owasp.org/www-project-automated-threats-to-web-applications/      |
| NIST Secure Software Development Framework                     | https://csrc.nist.gov/Projects/ssdf                                       |
| Saudi Data and Artificial Intelligence Authority - PDPL portal | https://dgp.sdaia.gov.sa/                                                 |
| Google Play - User Generated Content policy                    | https://support.google.com/googleplay/android-developer/answer/9876937    |
| W3C Web Content Accessibility Guidelines 2.2                   | https://www.w3.org/TR/WCAG22/                                             |
| PostgreSQL documentation                                       | https://www.postgresql.org/docs/                                          |
| pgvector project                                               | https://github.com/pgvector/pgvector                                      |
| Redis documentation                                            | https://redis.io/docs/latest/                                             |
| International Personality Item Pool                            | https://ipip.ori.org/                                                     |

Platform, legal and policy material changes over time. The Product, Security and Privacy owners MUST verify the current official version before a commercial release. References were reviewed during preparation of this Version 2.0 on 18 July 2026.

# Appendix H. Version 1 correction closure statement

The complete 168-item KB Correction document has been applied at the specification level. All answer-scoring AI, speech-to-text, transcript, model/prompt, scoring-worker and AI cost paths have been removed. Reciprocal scoring, hidden fairness strikes, penalties, automatic loss, double disqualification, experience and titles are integrated across decisions, requirements, business rules, journeys, NFRs, architecture, APIs, data, privacy, security, observability, testing, roadmap and release gates. Version 1 is superseded and must not be used as an implementation source.

| **Controlled content dependency:** This KB intentionally does not invent the final 100 assessment items, their complete 100 x 32 weight matrix, legal entity information, signed processor contracts or measured production results. Those are controlled artefacts with explicit acceptance gates. Inventing them in prose would make the document less trustworthy, not more complete. |
|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|

# Document approval

| **Approval role**        | **Name**        | **Decision/date** |
|--------------------------|-----------------|-------------------|
| Product Owner            | To be completed |                   |
| Architecture Owner       | To be completed |                   |
| Security Owner           | To be completed |                   |
| Privacy/Legal Owner      | To be completed |                   |
| Trust and Safety Owner   | To be completed |                   |
| Operations/Release Owner | To be completed |                   |

Document status until signatures: complete implementation baseline, pending organisational and legal approvals. After approval, deviations require an ADR and a new document version.
