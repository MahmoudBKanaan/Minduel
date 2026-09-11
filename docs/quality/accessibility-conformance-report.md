# Accessibility conformance report

**Document control**

| Attribute | Value |
|-----------|--------|
| Knowledge Base | Version 2.0 §34, §8.5–8.6, §40 AccessibilityLocalisation |
| Ticket | 2357 |
| Standard intent | WCAG 2.2 AA (product intent; not a formal ATAG/VPAT filing unless attached) |
| Status | Template — map evidence before claiming conformance |
| Platforms | Android (primary), admin-web |

This report maps **critical journeys** to **automated** and **human** evidence. Empty evidence paths mean the AccessibilityLocalisation release gate must stay **NOT_READY**.

---

## 1. Critical journeys

| Journey ID | Description | Screens (KB §8.5) | Languages |
|------------|-------------|-------------------|-----------|
| J-FIRST-RUN | First-run onboarding to home | S-01…S-10 | EN, AR |
| J-ASSESSMENT | Affinity assessment complete | S-07…S-09 | EN, AR |
| J-QUEUE | Random / competition queue + match accept | S-12…S-15 | EN, AR |
| J-BATTLE | Connect, rounds, recovery, result | S-16…S-20 | EN, AR |
| J-SAFETY | Report / block | S-23 | EN, AR |
| J-PRIVACY | Privacy, export, deletion | S-24 | EN, AR |
| J-ADMIN | Administration portal workflows | Admin routes | EN, AR |

---

## 2. Automated evidence map

| Control area | Automated artefact | Journey coverage | Last run / status |
|--------------|-------------------|------------------|-------------------|
| Axe (admin routes + modals) | `admin-web/src/test/axe-routes-modals.test.tsx` | J-ADMIN | Record pass/fail + commit |
| Axe (application shell) | `admin-web/src/test/accessibility.test.tsx` | J-ADMIN | |
| Keyboard-only admin workflows | `admin-web/src/test/keyboard-workflows.test.ts` | J-ADMIN | |
| Screen semantics S-01…S-27 EN/AR | `ScreenA11yCatalogueTest` | All participant journeys | Device/Gradle when available |
| TalkBack journey catalogue | `TalkBackJourneyCatalogueTest` | J-FIRST-RUN…J-PRIVACY | Offline contract; device TalkBack pending |
| Live announcements (no strikes) | `LiveEventAnnouncerTest` | J-QUEUE, J-BATTLE | |
| Font scale golden matrix | `FontScaleGoldenMatrixTest` | All | Device screenshots pending |
| Safety ≤2 actions @ max scale | `BattleSafetyReachabilityTest` | J-BATTLE | |
| Touch targets 48dp / 44px | `TouchTargetPolicyTest`, a11y-policies | All | |
| Focus order LTR/RTL | `FocusOrderPolicyTest` | All | |
| Reduced motion | `ReducedMotionPolicyTest` | All | |
| Non-colour status | `NonColorStatusSemanticsTest` | All | |
| WCAG AA contrast tokens | `ContrastTokensTest`, `contrast.ts` | All | |
| Offline batch 2346–2350 | `build/evidence/accessibility/batch-2346-2350.json` | Cross-cutting | When generated |
| Locale parity | `tools/i18n/check_locale_parity.py` | Localisation | |
| Release blocker (critical defects) | `tools/release/block_accessibility_localisation_release.py` | Gate | Ticket 2358 |

---

## 3. Human evidence map

| Control area | Method | Journey | Reviewer | Date | Evidence path |
|--------------|--------|---------|----------|------|---------------|
| TalkBack full pass | Device TalkBack script | J-FIRST-RUN, J-ASSESSMENT, J-QUEUE, J-BATTLE, J-SAFETY, J-PRIVACY | | | `build/evidence/accessibility/talkback/` |
| Font scale screenshots | Device golden 1.0 / 1.3 / 2.0 LTR+RTL | Representative S-0x | | | `build/evidence/android-ui/font-scale/` |
| Contrast visual QA | Human + automated ratios | All | | | |
| Bilingual wording | Side-by-side EN/AR | Content + UI | | | See bilingual-release-report.md |
| Keyboard admin | Human keyboard-only rehearsal | J-ADMIN | | | |
| Accessibility scanner | Android Accessibility Scanner | S-01…S-27 | | | |

---

## 4. Known defects

| ID | Severity | Journey | Description | Status | Blocks release? |
|----|----------|---------|-------------|--------|-----------------|
| _none recorded_ | | | | | |

**Critical blockers (ticket 2358):** critical a11y defect; untranslated mandatory content; unreviewed Arabic assessment content; mixed-language battle defect.

---

## 5. Conformance statement

Until human TalkBack, device font-scale goldens, and AccessibilityLocalisation gate approvers are recorded:

> Minduel does **not** claim WCAG 2.2 AA conformance for commercial production. Automated contracts and catalogues reduce risk; they do not replace human evaluation or §40 gate evidence.

| Role | Name | Date | Outcome |
|------|------|------|---------|
| Engineering (a11y owner) | | | |
| Product | | | |
| Localisation Lead | | | |
| QA Lead | | | |

**Gate AccessibilityLocalisation:** ☐ NOT_READY ☐ READY

---

## 6. References

- KB §34, §8.5–8.6, §40  
- `docs/quality/bilingual-release-report.md`  
- `docs/engineering/accessibility-rtl-localisation.md`  
- `docs/release/release-gates.yaml`  
