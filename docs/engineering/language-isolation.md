# Language isolation (tickets 2324–2329)

KB D-004 / §2.5 / §34.

| Rule | Implementation |
|------|----------------|
| Only `en` and `ar` | `LanguageCode`, `ContentLanguage`, `SupportedLanguage` |
| No device-locale inference for battles | `fromDeviceLocale` always empty / null |
| RTL QA force Arabic | Android `rtlTest` flavour + `force_arabic_rtl` |
| Immutable language on entities | assessment/competition/question versions, queue partition, match, battle |
| Cross-language reject | `LanguageIsolation`, `CrossLanguageGuard` |
| Vector math language-neutral | `AffinityVectorCalculator` + `AffinityVectorProvenance` |
| Arabic is reviewed content | `ReviewedLocalisationPolicy` (no runtime MT) |

Migrations: `V050__assessment_version_language.sql`, `V051__affinity_vector_language_provenance.sql`.
