# Local TLS certificates

Run `python scripts/create-local-tls.py` before starting the local stack. The script creates a 30-day self-signed RSA-3072 certificate for `localhost`, `127.0.0.1` and `::1` under the ignored `build/local-tls/` directory. `--force` explicitly replaces an existing certificate.

These certificates and keys are disposable development credentials. They MUST NOT be copied to staging or production, trusted outside a developer machine, committed, shared, or reused. Staging and production certificates come only from the approved secrets and certificate-management service.
