# Redis module verification

Runs format checking, validation, TFLint, Checkov, OPA policy tests and mocked plan assertions for the
exact Redis 8.8 image baseline, three-zone placement, private networking, CMEK, TLS-only data and Sentinel
ports, authentication bootstrap, bounded memory, deletion protection and monitoring. No resources are
created by the mocked plan assertions.

These commands are intentionally opt-in. They were added but not executed as part of backlog item 1976.
