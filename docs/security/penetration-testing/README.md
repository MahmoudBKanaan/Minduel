# Independent penetration-testing control

The Security owner commissions an independent supplier against the exact signed release candidate
identified in `engagement.yaml`. The supplier must be organizationally independent from implementation,
complete the conflict check, accept the rules of engagement, and test the backend, administration web
application and Android application together on production-shaped staging using synthetic accounts.

`status: NOT_COMMISSIONED` is intentional until a supplier, immutable artifacts, approved window and
contracts exist. Repository documentation is not evidence that the external test occurred.

## Finding lifecycle

The supplier delivers `machine-readable-findings.json` conforming to `finding.schema.json`. Security
imports the complete file with `tools/security/import_pentest_findings.py`; selective import is forbidden.
Each imported record keeps the external ID, affected artifact/digest, severity, exploitability, evidence
reference, owner, remediation state and source-report digest. Evidence must be redacted and encrypted;
tokens, report notes, assessment answers, vectors and real participant data are prohibited.

Critical/high findings block release while open, unassessed or inadequately retested. After remediation,
the independent supplier retests the exact fixed artifact and records `PASS` or `FAIL`, tester identity,
UTC date and evidence reference. Internal confirmation alone is not an independent retest. A time-limited
risk acceptance requires the Security owner plus an independent accountable risk approver, rationale,
expiry and compensating controls; acceptance does not erase the finding.

The release evidence pack contains the signed scope, supplier independence evidence, report digest,
complete import result, remediation commits/artifact digests, independent retest report, residual-risk
decisions and a deterministic evidence manifest. Material authentication, authorization, media,
administration or infrastructure changes trigger a new independent engagement.
