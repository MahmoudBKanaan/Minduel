# ACP-1 fairness / proxy analysis — limitations

| Field | Value |
|-------|--------|
| KB | §10.6 fairness/proxy review; D-007; BR-009; BR-050; §5 data minimisation |
| Related | `analysis/fairness_proxy.py`, `DATA_DICTIONARY.md`, `PROTOCOL.md` |
| Status | Normative for interpretation of fairness outputs |

## 1. Purpose

Fairness and proxy analyses estimate whether **permitted, minimised audit strata** experience systematically worse confidence, matching eligibility, completion or severe-safety rates under ACP-1.  
They **do not** claim clinical fairness, legal disparate-impact certification, or completeness over all protected classes.

## 2. Legally approved, minimised audit fields only

Analyses may use **only** fields allowed in the research data dictionary and operational audit aggregates, for example:

| Allowed (when collected with consent / product gate) | Use |
|------------------------------------------------------|-----|
| `language` (`en` \| `ar`) | Primary isolation strata |
| `age_band` (coarse bands or `prefer_not`) | Optional fairness cell |
| `region_band` (ISO country or `prefer_not`) | Optional coarse geography |
| `completion_status`, `matching_eligible`, `quality_state` | Outcome / eligibility |
| Aggregate confidence / duration / contradiction flags | Quality proxies |
| De-identified pair completion / satisfaction / severe_safety_flag | Product outcomes |

## 3. Unavailable protected-attribute limitations

Minduel **does not collect** the following for matching or routine research extracts (D-007, D-027, data dictionary prohibitions):

| Attribute | Status in ACP-1 fairness pipeline |
|-----------|-------------------------------------|
| Gender / sex | **Unavailable** — not collected as matching or required research field |
| Precise age (date of birth beyond adult gate) | **Unavailable** — only coarse `age_band` if volunteered |
| Ethnicity / race | **Unavailable** |
| Religion | **Unavailable** |
| Disability / health status | **Unavailable** |
| Exact location (GPS / street) | **Unavailable** |
| Sexual orientation | **Unavailable** |
| Direct identifiers (name, email, phone, government ID) | **Unavailable** in analyst extracts |

### Implications

1. **No DIF / fairness test by gender, ethnicity, religion or disability** can be executed on production-minimised data because the attributes are not present.
2. Residual risk remains that unmeasured attributes correlate with language, region band or device/channel; language isolation reduces cross-language confounding but does not eliminate within-language proxies.
3. Absence of a significant gap on available strata **does not prove** fairness for unmeasured protected groups.
4. Staff must **not** enrich research datasets with prohibited attributes “for fairness completeness” without a separate legal basis, DPIA update and protocol amendment.

## 4. What “proxy review” means here

- Check whether **allowed** strata show systematically worse confidence, eligibility, abandonment or severe-safety rates.
- Investigate whether interest-family or other vector dimensions act as unintended proxies for blocked attributes (heuristic correlation with language/region only).
- Document **coverage gaps** (this file) in every fairness report.

## 5. Publication rule

A fairness section in `VALIDATION_REPORT.md` must restate:

> Protected attributes listed as unavailable were not analysed. Results are limited to legally approved minimised audit fields and cannot support high-impact decisions (BR-050).
