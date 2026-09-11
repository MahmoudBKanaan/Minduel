# ACP-1 Product Validation Protocol

| Field | Value |
|-------|--------|
| Instrument | Assessment Content Pack **ACP-1** |
| Knowledge Base | Minduel KB v2.0 §10 (Affinity assessment and vector model), §10.6 validation programme |
| Decisions | D-001, D-005, D-006, D-007, D-023, D-027, D-037, D-039; BR-004, BR-050, BR-053 |
| Document status | Controlled research protocol — **not** a clinical trial protocol |
| Commercial use | Results may support **candidate** refinement only; **PRODUCTION_APPROVED** requires completed programme evidence |

---

## 1. Purpose and product-purpose hypothesis

### 1.1 Purpose

Validate whether the ACP-1 100-item binary self-report instrument produces a **versioned 32-dimensional Affinity Vector** that is:

1. **Internally coherent** enough for conversational compatibility estimation (reliability, item behaviour, consistency signals);
2. **Meaning-equivalent** across **English** and **Arabic** adult cohorts after independent localisation review (not word-for-word only);
3. **Product-predictive** for safe conversational outcomes (post-battle satisfaction, completion, safety signals)—**not** medical, psychiatric, employment, credit, insurance or educational outcomes;
4. **Fair enough** that protected attributes are **not** used as similarity weights and that no group is systematically harmed by confidence, matching eligibility or safety outcomes attributable to the instrument.

### 1.2 Product-purpose hypothesis (primary)

> Adults who complete ACP-1 under the production-shaped flow, within a single language partition, obtain Affinity Vectors such that **higher confidence-aware affinity similarity** associates with **higher post-session conversational satisfaction and session completion**, and **does not associate** with elevated severe safety outcomes, after hard filters (adult eligibility, language isolation, blocks).

### 1.3 Secondary hypotheses

| ID | Hypothesis |
|----|------------|
| H-S1 | Dimension-level internal consistency and test–retest (within retake policy) meet pre-specified reliability floors for production candidacy. |
| H-S2 | English and Arabic item sets show acceptable differential item functioning (DIF) after cognitive revision; residual DIF items are revised or rejected. |
| H-S3 | Consistency-pair contradiction rates and speed flags reduce confidence without inventing diagnostic labels. |
| H-S4 | Item quality coefficients improve calibration of confidence without changing peer-scoring rules. |

### 1.4 Explicit non-claims

ACP-1 and this protocol **do not** claim clinical validity, diagnostic utility, personality diagnosis, universal cultural completeness, IQ, employability, romantic compatibility or suitability for high-impact automated decisions (**D-001**, **BR-050**, KB §10.1).

---

## 2. Populations and language cohorts

### 2.1 Target product population

Pseudonymous adults (**age ≥ 18**) eligible for Minduel live interaction under Saudi PDPL-aligned adult gate and Version 1 language support.

### 2.2 Research cohorts (isolated)

| Cohort | Language | Queue / content partition | Notes |
|--------|----------|---------------------------|--------|
| **EN** | English (`en`) | English assessment items, English UI copy | No mixing with AR responses or weights at analysis time without explicit bilingual linkage keys |
| **AR** | Arabic (`ar`) | Independently reviewed Arabic items | Meaning review required; not machine-only translation |

Hard **language isolation** (KB **D-004**): every research session, analysis strata and content version is tagged with **exactly one** language. Cross-language matching is out of scope for Version 1 validation.

### 2.3 Sub-populations (optional strata, not matching features)

For **fairness / proxy review only**, de-identified strata may include coarse region of residence (country or ISO region), age band (e.g. 18–24, 25–34, …), and language cohort. **Gender, precise age, disability, religion, ethnicity, health status and exact location are not similarity weights** (**D-007**, **BR-009**) and are **not** required research fields (see DATA_DICTIONARY and schema).

---

## 3. Inclusion and exclusion criteria

### 3.1 Inclusion

- Age **≥ 18** with recorded adult-eligibility attestation consistent with product gate.
- Voluntary research/pilot consent version accepted (see §5).
- Single primary language cohort selected: `en` or `ar`.
- Able to complete a binary self-report assessment on a supported client (or supervised pilot tool) without audio recording of answers.
- For predictive stages: eligible for **non-production** or **staged** battle simulation / soft-launch environments where peer scoring still applies (**D-010**).

### 3.2 Exclusion

- Age under 18 or failed adult eligibility.
- Withdrawal of consent or deletion request before analysis freeze.
- Duplicate/fraudulent accounts (automation signals, collusion flags) per abuse policy.
- Incomplete mandatory 100 items at final submission for primary vector analyses (partial vectors are not random-match eligible per KB §10.5).
- Sessions that collected prohibited sensitive fields outside the approved data dictionary.

### 3.3 Withdrawal

Participants may withdraw at any time. Identifiers are unlinked per privacy controls; already-aggregated published statistics are not re-identified.

---

## 4. Design overview (validation stages)

Aligned with KB §10.6:

| Stage | Minimum evidence |
|-------|------------------|
| Expert review | Clarity, dimension coverage, sensitivity, non-diagnostic wording |
| Cognitive interviews | EN and AR adults explain item meaning; ambiguous items revised |
| Pilot | Completion, distributions, consistency, item behaviour, language differences |
| Product validity | Vector similarity vs post-battle satisfaction, safety, completion — **not** medical outcomes |
| Fairness / proxy review | Systematic worse confidence, matching or safety outcomes by group |
| Release monitoring | Drift, retake, abandonment, outcome correlation (post-launch ops) |

Material item, localisation, weight or scoring-quality changes **invalidate** prior approval and require **re-run of validation analyses** (KB programme continuity).

---

## 5. Consent

1. Separate **research/pilot** consent (or product pilot flag) from commercial ToS where the population is research-only.
2. Plain-language disclosure that:
   - the instrument is **not diagnostic or clinical**;
   - data are used to evaluate **conversational matching product quality**;
   - peer scores remain opponent-only scoring in any live battle (**D-010**);
   - calls are **not recorded** for scoring (**D-019**).
3. Versioned consent artefact ID recorded on each participant research record.
4. Right to withdraw, export and deletion per product privacy design and PDPL baseline (**D-026**).

---

## 6. Sample-size rationale

Exact N is frozen in the analysis plan appendix before pilot open; the following **minimum planning targets** apply unless a statistician-approved amendment is filed:

| Analysis | Planning rationale | Minimum target (per language cohort, unless noted) |
|----------|--------------------|-----------------------------------------------------|
| Cognitive interviews | Saturation of meaning issues | ≥ 8 interviews EN, ≥ 8 AR (or until no new critical ambiguity) |
| Pilot completion / item endorsement | Stable proportions ± reasonable SE | ≥ 200 completers per language for descriptive item stats |
| Internal reliability (e.g. dimension α / ω, polychoric where applicable) | Precision for 32 dimensions with sparse coverage | ≥ 300 completers per language preferred; stop early only per §8 |
| DIF (EN vs AR linked items) | Detect moderate DIF on keyed items | ≥ 250 completers per language for primary DIF pass |
| Product predictive (soft-launch / staged battles) | Correlation of pair similarity with satisfaction/completion | ≥ 150 completed rated sessions with both vectors eligible |
| Fairness review | Stratum cell sizes for proxy checks | Prefer ≥ 50 per reported stratum; suppress small cells |

**Rationale summary:** ACP-1 is a **product instrument**, not a medical device study. Sample sizes prioritise **stable item statistics**, **language equivalence checks** and **directional product associations** with pre-registered uncertainty reporting—not clinical effect sizes.

---

## 7. Analysis plan (summary)

Full statistical specifications live in companion analysis notebooks under `research/ACP-1/analysis/` when published. This protocol fixes the **intent**:

1. **Data quality:** completion time, abandonment, one-sided responding, consistency-pair contradiction rate, missingness (should be zero at complete).
2. **Item analysis:** endorsement rates, item–dimension associations given signed weights, reverse-key verification.
3. **Reliability:** dimension-level internal consistency; optional short-interval retest within support-approved window (product retake cooldown is 30 days for production; pilot may use shorter research-only retest with separate consent).
4. **Structure:** exploratory checks that weights/coverage match 32-dimension design; no claim of Big Five clinical structure.
5. **DIF / localisation:** EN–AR linked stable keys; flag items for revision.
6. **Confidence model:** verify confidence formula inputs (coverage, consistency, answered_ratio, item_quality) behave as specified in KB §10.5.
7. **Product validity:** pre-registered association of confidence-aware pair score with satisfaction, completion and **absence** of elevated severe safety correlation attributable to high similarity.
8. **Fairness:** compare confidence, eligibility and safety outcomes across permitted strata; investigate proxy leakage.
9. **Decision package:** rejected items, final coefficients, lifecycle recommendation (`candidate` vs `PRODUCTION_APPROVED` evidence).

All analyses use **pseudonymous research IDs**; no opponent receives another user’s vector (**BR-007**).

---

## 8. Stop rules

| Trigger | Action |
|---------|--------|
| Serious safety signal linked to instrument wording | Immediate pause of pilot recruitment; content freeze; safety review |
| Material data-protection incident | Pause; legal/privacy incident process |
| Consent artefact invalid or wrong version deployed | Pause affected cohort; re-consent or discard |
| Sample fraud rate exceeds pre-set threshold | Pause; clean dataset; amend N |
| Interim reliability far below floor **and** item revision required | Stop analysis for production candidacy; return to expert/cognitive stage |
| DIF / fairness finding requiring redesign of > predefined % of items | Halt production-approval path; new content version |
| Any request to use results for clinical, employment, credit or similar | **Hard stop** — out of scope (**BR-050**) |

Stop rules do **not** force “pass” decisions. Negative results are first-class outcomes and are recorded in `VALIDATION_REPORT.md` when produced.

---

## 9. Privacy and security controls

| Control | Requirement |
|---------|-------------|
| Data minimisation | Collect only fields in `DATA_DICTIONARY.md` / `schema/participant-data.schema.json` |
| Prohibited attributes | No unnecessary health, religion, ethnicity, disability, exact location or direct personal identifiers in research extracts |
| Identifiers | Research participant ID is a random pseudonym; production account IDs only on need-to-know linkage table with restricted role |
| Media | No call recording; no answer-audio upload for scoring (**D-019**) |
| Access roles | See data dictionary: `research_analyst`, `content_author`, `content_reviewer`, `privacy_officer`, `security_admin` |
| Retention | Purpose-limited; pilot microdata retained only for stated analysis + audit window; then delete or irreversible aggregate |
| Cross-border | Documented processor list; PDPL baseline (**D-026**) |
| Publication | Aggregate statistics and content hashes only; no row-level public release |
| Two-person content | Author ≠ final approver for production content (**BR-053**) |

---

## 10. Content and versioning controls

- ACP-1 items, 100×32 weights, reverse keys, consistency pairs, quality coefficients and localisations are **controlled artefacts**.
- Validators: `research/ACP-1/tools/content_pack_validator.py` and contracts under `contracts/content/`.
- Material change ⇒ new content version + **re-run validation analyses**.
- Candidate packs remain `candidate_not_production_approved` until the full evidence set in `config/product/assessment-policy.json` is satisfied.

---

## 11. Roles and responsibilities

| Role | Responsibility |
|------|----------------|
| Product owner | Product hypothesis, stop decisions for product risk |
| Content author | Draft items/weights (cannot sole-approve production) |
| Content reviewer | Independent bilingual and sensitivity review |
| Research analyst | Analysis execution per plan; no silent metric changes |
| Privacy officer | Consent, retention, access, deletion |
| Safety lead | Safety signals and pilot pause authority |
| Academic context | May use candidate packs for vertical-slice evidence (**D-039**) without claiming commercial approval |

---

## 12. Deliverables

| Artefact | Path / location |
|----------|-----------------|
| This protocol | `research/ACP-1/PROTOCOL.md` |
| Data dictionary | `research/ACP-1/DATA_DICTIONARY.md` |
| Participant schema | `research/ACP-1/schema/participant-data.schema.json` |
| Content pack validator | `research/ACP-1/tools/content_pack_validator.py` |
| Limitations statement | `research/ACP-1/LIMITATIONS.md` (when issued) |
| Validation report | `research/ACP-1/VALIDATION_REPORT.md` (when issued) |
| Immutable pack hashes | Release evidence pack on production approval |

---

## 13. Document control

| Version | Date | Notes |
|---------|------|-------|
| 0.1 | 2026-07-26 | Initial protocol for ACP-1 candidate programme (tickets 2359+) |

Changes to hypothesis, inclusion, sample-size floors, stop rules or privacy controls require version bump and dual acknowledgement (research + privacy).
