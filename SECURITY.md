# Security Policy

## Supported versions

Minduel has no commercially released production version. The current repository baseline is documentation/governance Version 2.0 and receives security corrections while it remains the active Knowledge Base baseline.

| Version | Supported |
|---|---|
| Knowledge Base and governance 2.0.x | Yes |
| Knowledge Base 1.0 and superseded baselines | No |
| Unreleased Android/backend prototypes | No production-support claim |

Once software is released, this table MUST identify exact supported release lines and end-of-support dates. Unsupported application and dependency versions must be blocked or degraded safely under NFR-035.

## Private vulnerability reporting

Do not disclose a suspected vulnerability in a public issue, discussion, pull request, chat room or social channel.

1. Use the repository host's **private security advisory / private vulnerability reporting** facility.
2. If that facility is unavailable, privately contact the named Security Owner through the organisation-approved channel in the controlled operational contact register.
3. Include affected version/commit, component, impact, reproducible steps, proof of concept, relevant logs with secrets removed and a safe contact method.
4. Do not access data that is not yours, disrupt availability, record calls, exfiltrate information or perform social engineering.
5. The Security Owner opens a restricted case, preserves the report, assigns severity and coordinates remediation and disclosure.

A verified private reporting channel and named on-call Security Owner are external operational prerequisites. Until provisioned, the repository is not ready for public vulnerability intake or commercial release.

## Response and remediation targets

| Severity | Acknowledgement / triage target | Remediation or containment target |
|---|---|---|
| Critical / SEV-1 | Immediate page; incident command within 15 minutes | Contain immediately; remediate before release |
| High / SEV-2 | Page within 15 minutes; owner engaged within 30 minutes | Remediate within 14 days, or approve compensating controls and time-bounded risk acceptance |
| Medium / SEV-3 | Response within four business hours | Target and owner set through severity review |
| Low / SEV-4 | Acknowledge through planned work intake | Planned remediation based on risk |

Targets begin when Minduel receives the report through the approved channel. Legal, privacy and affected-user notification obligations may require faster action. Closure requires retest evidence, traceability and accepted residual risk.

