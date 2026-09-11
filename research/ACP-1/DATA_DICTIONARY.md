# ACP-1 Research Data Dictionary

| Field | Value |
|-------|--------|
| Instrument | ACP-1 validation programme |
| Schema | `research/ACP-1/schema/participant-data.schema.json` |
| Protocol | `research/ACP-1/PROTOCOL.md` |
| KB references | §5 privacy lifecycle, §10 assessment, D-007, D-019, D-027, BR-007, BR-050 |

This dictionary lists **every** field permitted in ACP-1 research extracts and pilot analysis tables.  
Fields **not** listed here must not appear in research datasets. Machine validation uses the JSON Schema (ticket 2361).

---

## 1. Coding conventions

| Convention | Rule |
|------------|------|
| Language | `en` \| `ar` only (Version 1) |
| Binary answers | `A` / `B` labels; encoded `s_i ∈ {+1, -1}` per pack `response_encoding` |
| Booleans | JSON `true` / `false` |
| Timestamps | ISO-8601 UTC (`date-time`) |
| Duration | Integer milliseconds unless noted |
| Null | Omitted or JSON `null` only when field is optional |
| Free text | Forbidden except controlled short codes listed below |

---

## 2. Prohibited categories (must never be collected in this extract)

| Category | Examples (non-exhaustive) | Reason |
|----------|---------------------------|--------|
| Direct identifiers | Legal name, email, phone, government ID, street address | Data minimisation; pseudonymity |
| Health | Diagnoses, symptoms, medications, disability detail | D-007 / sensitivity |
| Religion | Affiliation, practice | Protected attribute; not matching weight |
| Ethnicity / race | Self-ID race/ethnicity | Protected; not matching weight |
| Disability status | Impairment labels | Protected; not matching weight |
| Exact location | GPS, precise geohash, street | D-027 |
| Call / answer audio | Recordings, ASR transcripts for scoring | D-019 |
| Opponent private vector | Full 32-d vector of another user | BR-007 |
| Clinical scores | Diagnostic scales, clinical cut-offs | BR-050 / D-001 |

---

## 3. Access roles

| Role code | May access |
|-----------|------------|
| `research_analyst` | Pseudonymous research rows, aggregates, content metadata (no linkage table) |
| `content_author` | Content packs, item text, weights (not participant microdata by default) |
| `content_reviewer` | Content packs + review notes; two-person approval |
| `privacy_officer` | Consent versions, retention, deletion tickets, linkage under dual control |
| `security_admin` | Access logs, incident artefacts |
| `safety_lead` | De-identified safety outcome aggregates; escalations under dual control |
| `system` | Automated ETL within policy |

---

## 4. Field catalogue

Retention codes:

- **R-PILOT**: retain until pilot analysis freeze + 24 months audit, then delete or irreversible aggregate  
- **R-CONSENT**: retain while required to demonstrate consent + statutory minimum  
- **R-CONTENT**: content versions retained for product lifetime + historical battle references  
- **R-SESSION**: session operational logs per product retention schedule  
- **R-AGG**: aggregates may be retained indefinitely without re-identification path  

Sensitivity: `public` | `internal` | `confidential` | `restricted`

### 4.1 Study and consent

| Field | Type / coding | Purpose | Sensitivity | Retention | Access |
|-------|---------------|---------|-------------|----------|--------|
| `schema_version` | string, e.g. `"1.0"` | Pin extract shape | internal | R-PILOT | research_analyst, privacy_officer |
| `study_id` | string, const pattern `ACP-1-VAL` | Study identifier | internal | R-PILOT | research_analyst |
| `protocol_version` | string | Link to PROTOCOL.md version | internal | R-PILOT | research_analyst, privacy_officer |
| `consent_version_id` | string | Which consent text was accepted | confidential | R-CONSENT | privacy_officer, research_analyst |
| `consent_accepted_at` | date-time UTC | Consent timestamp | confidential | R-CONSENT | privacy_officer |
| `research_opt_in` | boolean | Explicit research processing flag | confidential | R-CONSENT | privacy_officer |

### 4.2 Participant identity (pseudonymous)

| Field | Type / coding | Purpose | Sensitivity | Retention | Access |
|-------|---------------|---------|-------------|----------|--------|
| `research_participant_id` | UUID string | Stable research pseudonym | confidential | R-PILOT | research_analyst, privacy_officer |
| `account_link_token` | opaque string **optional**, never in analyst export | Dual-control link to production account | restricted | R-PILOT | privacy_officer, security_admin only |
| `language` | `en` \| `ar` | Cohort / isolation key | internal | R-PILOT | research_analyst |
| `adult_eligible` | boolean | Inclusion gate (must be true) | confidential | R-PILOT | research_analyst, privacy_officer |
| `age_band` | enum: `18-24`, `25-34`, `35-44`, `45-54`, `55-64`, `65-plus`, `prefer_not` **optional** | Fairness strata only | confidential | R-PILOT | research_analyst (aggregate prefer) |
| `region_band` | ISO 3166-1 alpha-2 **or** `prefer_not` **optional** | Coarse region for fairness only; **not** exact location | confidential | R-PILOT | research_analyst |

### 4.3 Assessment session

| Field | Type / coding | Purpose | Sensitivity | Retention | Access |
|-------|---------------|---------|-------------|----------|--------|
| `assessment_id` | string, e.g. `ACP-1` | Instrument family | internal | R-CONTENT | research_analyst, content_* |
| `assessment_version` | string | Pack semantic version | internal | R-CONTENT | research_analyst, content_* |
| `content_hash` | sha256 hex 64 | Immutable pack binding | internal | R-CONTENT | research_analyst, content_reviewer |
| `vector_algorithm_version` | string | Formula version | internal | R-CONTENT | research_analyst |
| `session_id` | UUID | Assessment attempt | confidential | R-PILOT | research_analyst |
| `session_started_at` | date-time | Start | confidential | R-PILOT | research_analyst |
| `session_completed_at` | date-time \| null | Complete time | confidential | R-PILOT | research_analyst |
| `completion_status` | `in_progress` \| `completed` \| `abandoned` \| `withdrawn` | Funnel metrics | internal | R-PILOT | research_analyst |
| `items_answered_count` | integer 0–100 | Coverage | internal | R-PILOT | research_analyst |
| `duration_ms` | integer ≥ 0 | Speed / quality flag input | internal | R-PILOT | research_analyst |
| `client_platform` | `android` \| `pilot_web` \| `supervised` | Channel | internal | R-PILOT | research_analyst |
| `implausibly_fast` | boolean | Quality flag (does not auto-label personality) | internal | R-PILOT | research_analyst |

### 4.4 Item responses

| Field | Type / coding | Purpose | Sensitivity | Retention | Access |
|-------|---------------|---------|-------------|----------|--------|
| `responses` | array of objects | Per-item answers | confidential | R-PILOT | research_analyst |
| `responses[].item_id` | string stable key | Item identity | internal | R-PILOT | research_analyst, content_* |
| `responses[].ordinal` | integer 1–100 | Presentation order | internal | R-PILOT | research_analyst |
| `responses[].answer_label` | `A` \| `B` | UI label chosen | confidential | R-PILOT | research_analyst |
| `responses[].answer_value` | `1` \| `-1` | Encoded s_i | confidential | R-PILOT | research_analyst |
| `responses[].answered_at` | date-time | Latency analysis | confidential | R-PILOT | research_analyst |
| `responses[].latency_ms` | integer ≥ 0 **optional** | Item timing | confidential | R-PILOT | research_analyst |

### 4.5 Derived vector and quality (server-authoritative)

| Field | Type / coding | Purpose | Sensitivity | Retention | Access |
|-------|---------------|---------|-------------|----------|--------|
| `vector_version_id` | UUID \| string | Versioned vector instance | confidential | R-PILOT | research_analyst |
| `vector` | number[32] in \[-1, 1\] | Affinity Vector | confidential | R-PILOT | research_analyst |
| `confidence` | number[32] in \[0, 1\] | Per-dimension confidence | confidential | R-PILOT | research_analyst |
| `coverage` | number[32] in \[0, 1\] | Weight coverage | confidential | R-PILOT | research_analyst |
| `answered_ratio` | number \[0, 1\] | Global answer completeness | internal | R-PILOT | research_analyst |
| `consistency_score` | number \[0, 1\] | 1 − weighted contradiction rate | confidential | R-PILOT | research_analyst |
| `contradiction_rate` | number \[0, 1\] | Consistency-pair signal | confidential | R-PILOT | research_analyst |
| `quality_state` | `VALID` \| `REVIEW_REQUIRED` \| `RETAKE_REQUIRED` | Product quality enum | internal | R-PILOT | research_analyst |
| `matching_eligible` | boolean | Whether vector passes product quality for random match | internal | R-PILOT | research_analyst |
| `one_sided_response_flag` | boolean | Excessive same-pole responding | internal | R-PILOT | research_analyst |

### 4.6 Optional product-outcome linkage (predictive stage only)

Collected only when the participant completes a **staged / pilot** battle under protocol; never requires call recording.

| Field | Type / coding | Purpose | Sensitivity | Retention | Access |
|-------|---------------|---------|-------------|----------|--------|
| `outcome_session_id` | UUID **optional** | Link to pilot battle | confidential | R-SESSION / R-PILOT | research_analyst, safety_lead |
| `pair_research_id` | UUID **optional** | Pseudonymous pair key | confidential | R-PILOT | research_analyst |
| `pair_language` | `en` \| `ar` | Must match both participants | internal | R-PILOT | research_analyst |
| `pair_similarity_score` | number **optional** | Confidence-aware affinity score used | confidential | R-PILOT | research_analyst |
| `battle_completed` | boolean **optional** | Completion | internal | R-PILOT | research_analyst |
| `satisfaction_score` | integer 1–5 **optional** | Post-session product satisfaction | confidential | R-PILOT | research_analyst |
| `severe_safety_flag` | boolean **optional** | Aggregate safety outcome (no free-text notes) | restricted | R-PILOT | safety_lead, research_analyst (aggregate) |
| `termination_reason` | controlled enum **optional** | `completed`, `leave`, `disconnect`, `forfeit`, `moderation`, `other` | internal | R-PILOT | research_analyst |

### 4.7 Content metadata (pack-level, not per participant)

Documented for analysis joins; primary store is content registry.

| Field | Type / coding | Purpose | Sensitivity | Retention | Access |
|-------|---------------|---------|-------------|----------|--------|
| `item_id` | string | Stable item key | internal | R-CONTENT | content_*, research_analyst |
| `localisation` | `en` \| `ar` | Item language | internal | R-CONTENT | content_* |
| `reverse_key` | boolean | Reverse scoring flag | internal | R-CONTENT | content_*, research_analyst |
| `weights` | number[32] | Signed weights | internal | R-CONTENT | content_*, research_analyst |
| `item_quality` | number \[0, 1\] | Calibration coefficient | internal | R-CONTENT | content_*, research_analyst |
| `consistency_pair_id` | string \| null | Pair linkage | internal | R-CONTENT | content_*, research_analyst |
| `lifecycle` | enum | Content lifecycle state | internal | R-CONTENT | content_reviewer |
| `pack_sha256` | sha256 hex | Immutable hash | internal | R-CONTENT | content_reviewer |

---

## 5. Coding tables

### 5.1 `completion_status`

| Code | Meaning |
|------|---------|
| `in_progress` | Started, not final-submitted |
| `completed` | All mandatory items submitted; vector computed |
| `abandoned` | Stopped without complete submission |
| `withdrawn` | Consent withdrawn |

### 5.2 `quality_state`

Matches product complete-assessment contract:

| Code | Meaning |
|------|---------|
| `VALID` | Usable under current quality rules |
| `REVIEW_REQUIRED` | Flags warrant human/content review, not a diagnosis |
| `RETAKE_REQUIRED` | Product requires retake path |

### 5.3 `termination_reason`

| Code | Meaning |
|------|---------|
| `completed` | Normal 10-round finish |
| `leave` | User safety/exit leave |
| `disconnect` | Connectivity loss |
| `forfeit` | Protocol forfeit |
| `moderation` | Staff action |
| `other` | Bucketed residual (no free text) |

---

## 6. ETL and export rules

1. Default analyst export **excludes** `account_link_token`.
2. No export may add columns outside this dictionary without a protocol amendment and schema version bump.
3. Row-level exports are encrypted at rest; transfer only via approved channels.
4. Public or academic appendices use **aggregates** and **content hashes** only.
5. Re-identification attempts are prohibited and audited.

---

## 7. Document control

| Version | Date | Notes |
|---------|------|-------|
| 0.1 | 2026-07-26 | Initial dictionary for tickets 2360–2361 |
