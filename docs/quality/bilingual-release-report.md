# Bilingual release report

**Document control**

| Attribute | Value |
|-----------|--------|
| Knowledge Base | Version 2.0 §34, D-004, D-023, §13, §40 AccessibilityLocalisation |
| Tickets | 2351, 2356 |
| Status | Template — **NOT production sign-off** until reviewers complete the tables below |
| Languages | English (`en`), Arabic (`ar`) |
| Classification | Internal quality evidence |

This report lists reviewed content versions, reviewers, defects, resolutions and sign-off for commercial bilingual release. It is not evidence until every required row has objective completion data and named approvers.

---

## 1. Scope

| Conceptual family | Meaning-equivalence required | Independent AR review (no runtime MT) |
|-------------------|------------------------------|----------------------------------------|
| Assessment items / packs | Yes — same conceptual item EN + AR versions | Yes |
| Competitions | Yes — same conceptual competition EN + AR versions | Yes |
| Questions | Yes — same conceptual question EN + AR versions | Yes |
| UI strings (Android / admin / API) | Key parity EN/AR | Localisation review |
| Live journeys | Language purity (no unexpected cross-language copy) | Journey QA |

---

## 2. Reviewed content versions

Populate from content ops after each pack/catalogue release candidate.

| Conceptual ID | Kind | EN version ID | AR version ID | Equivalence status | Equivalence reviewer | Review date | Notes |
|---------------|------|---------------|---------------|--------------------|----------------------|-------------|-------|
| _TBD_ | ASSESSMENT_ITEM | _TBD_ | _TBD_ | PENDING_REVIEW | | | |
| _TBD_ | COMPETITION | _TBD_ | _TBD_ | PENDING_REVIEW | | | |
| _TBD_ | QUESTION | _TBD_ | _TBD_ | PENDING_REVIEW | | | |

**Machine-readable contract:** `BilingualMeaningEquivalence` (`STATUS_REVIEWED_EQUIVALENT` required for production).

**Arabic assessment content:** must use `ReviewedLocalisationPolicy` human-reviewed origin; machine translation origins are forbidden.

---

## 3. Localisation tooling evidence

| Artefact | Path | Result |
|----------|------|--------|
| EN/AR string parity (Android design-system) | `android/core-designsystem/src/main/res/values{,-ar}/strings.xml` | 67 keys (as of last offline batch) |
| Admin production keys | `admin-web/src/locales/` + `pnpm locales:check` | Required for build |
| Backend error messages | `backend/common/.../i18n/messages_{en,ar}.properties` | ErrorCode coverage required |
| Locale parity script | `tools/i18n/check_locale_parity.py` | Fail on missing required keys |
| Language purity guard | `LanguageJourneyGuard` | Ticket 2350 |
| Offline a11y/i18n batch | `build/evidence/accessibility/batch-2346-2350.json` | When generated |

---

## 4. Defects and resolutions

| Defect ID | Severity | Language | Description | Resolution | Verified by | Date |
|-----------|----------|----------|-------------|------------|-------------|------|
| _none recorded_ | | | | | | |

Severity guide: **Critical** = blocks release (untranslated mandatory content, unreviewed AR assessment, mixed-language battle, critical a11y). **High** = major journey impact. **Medium/Low** = polish.

---

## 5. Sign-off

Commercial **AccessibilityLocalisation** gate remains **NOT_READY** until all applicable boxes are complete with evidence paths.

| Role | Name | Date | Signature / identity | Outcome |
|------|------|------|----------------------|---------|
| Content Ops Lead | | | | |
| Localisation Lead | | | | |
| Assessment / Product | | | | |
| Trust & Safety (wording) | | | | |
| Engineering | | | | |
| Privacy/Legal (notices) | | | | |

**Overall bilingual sign-off:** ☐ NOT_READY ☐ READY (with evidence)

---

## 6. References

- KB §34 Accessibility, bilingual quality and inclusive design  
- KB §13 Catalogue quality gates  
- `docs/engineering/language-isolation.md`  
- `docs/engineering/accessibility-rtl-localisation.md`  
- `docs/quality/accessibility-conformance-report.md`  
