# Encoding and Localisation

## Encoding

All source, configuration, schema, content and documentation files MUST use UTF-8, LF line endings and a final newline. Unicode text is stored directly; lossy conversions, platform-default encodings and escaped text generated only to avoid UTF-8 are prohibited.

## User-facing strings

User-visible text MUST come from the applicable versioned English or Arabic localisation resource. Hard-coded user-facing strings in Kotlin, Java, TypeScript, layouts, server responses or notification builders are prohibited. Logs, protocol constants and developer diagnostics are not user copy but must not leak sensitive data.

Do not build user-facing sentences by concatenating fragments, variables or punctuation in a way that assumes English word order. Use named placeholders, plural/select rules and complete translatable messages. Translators control ordering, grammar and direction. API enum names and internal identifiers are never displayed directly.

## Arabic and RTL verification

English and Arabic are independently reviewed content variants, not machine-derived release substitutes. Every critical journey requires Arabic RTL testing covering:

- mirrored navigation and layout direction;
- icons whose meaning depends on direction;
- mixed Arabic/Latin text, numbers, aliases and punctuation;
- placeholder reordering, pluralisation and truncation;
- font scaling, wrapping, TalkBack order and accessible labels;
- live battle timers, scores and safety actions;
- screenshots or other objective evidence tied to the tested build.

A missing translation, English fallback in a critical journey, clipped text, incorrect semantic order or unreviewed safety/legal wording blocks release. Each queue, match, battle and content version remains exactly one language.

