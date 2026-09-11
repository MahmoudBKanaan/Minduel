# Localisation tooling (tickets 2318–2323)

| Script | Purpose |
|--------|---------|
| `check_locale_parity.py` | Fail on missing/unused required keys across Android, admin, backend |
| `pseudo_localise.py` | Expand EN + diacritics into en-XA / en_XA pseudo locales |
| `test_i18n_tooling.py` | Structural unit tests (do not treat as UI evidence) |

```bash
py -3 tools/i18n/check_locale_parity.py
py -3 tools/i18n/pseudo_localise.py --write
```

Admin production keys: `admin-web/src/locales/` + `pnpm locales:check`.
Glossary: `content/glossary/minduel-terms.csv`.
