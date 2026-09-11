# Accessibility, RTL and locale formatting (tickets 2330–2341)

| Ticket | Area | Primary types |
|--------|------|----------------|
| 2330 | Locale dates/times/decimals; UTC storage | `LocaleFormatters`, `InvariantDecimal` |
| 2331 | Arabic plurals + neutral wording | `ArabicPluralisation`, `GenderNeutralWording`, `values-ar/plurals.xml` |
| 2332 | RTL icons/nav; logical scores/timeline | `RtlLayoutSemantics` |
| 2333 | start/end layout | `StartEndLayout`, `Edge` |
| 2334 | TalkBack live controls | `TalkBackSemantics`, `BattleTalkBackMapper` |
| 2335 | Canvas → linear list | `AccessibleDiscoveryList` |
| 2336 | Min targets 48dp / 44px | `TouchTargetPolicy`, `--md-min-target` |
| 2337 | Focus order LTR/RTL | `FocusOrderPolicy`, `focusOrder.ts` |
| 2338 | Visible focus rings | admin `global.css` `:focus-visible` |
| 2339 | Reduced motion | `ReducedMotionPolicy`, `prefers-reduced-motion` |
| 2340 | Not colour-alone | `NonColorStatusSemantics`, `statusSemantics.ts` |
| 2341 | WCAG AA contrast tokens | `ContrastTokens`, `contrast.ts` |
| 2342 | Font/display scale layout | `FontScaleLayoutPolicy` |
| 2343 | Live SR announcements (no strikes) | `LiveEventAnnouncer` |
| 2344 | S-01..S-27 a11y matrix EN/AR | `ScreenA11yCatalogue`, `ScreenA11yCatalogueTest` |
| 2345 | Admin axe all routes/modals EN/AR | `axe-routes-modals.test.tsx` |
| 2346 | Font-scale golden LTR/RTL | `FontScaleGoldenMatrix` |
| 2347 | Keyboard-only admin workflows | `keyboardWorkflows.ts` |
| 2348 | TalkBack journeys | `TalkBackJourneyCatalogue` |
| 2349 | Safety ≤2 actions @ max scale | `BattleSafetyReachability` |
| 2350 | EN/AR journey language purity | `LanguageJourneyGuard` |

Peer scoring, server authority and no-recording rules are unchanged.

Offline batch: `py -3 tools/tests/run_a11y_test_batch_2346_2350.py --write-evidence`
