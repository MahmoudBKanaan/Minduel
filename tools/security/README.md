# Security verification entry points

These commands operate only on an approved immutable release candidate and write evidence beneath
`build/evidence/<releaseId>/security/`. They are intentionally not run during ordinary unit testing.

Static scanning requires all four immutable container digests:

```text
python tools/security/run_static_scans.py --release-id <id> \
  --image backend=sha256:<digest> --image admin-web=sha256:<digest> \
  --image livekit=sha256:<digest> --image coturn=sha256:<digest>
```

Normalize each native report to `{findings:[...]}`, then apply the release gate:

```text
python tools/security/evaluate_security_findings.py normalized-findings.json --output gate-result.json
```

Staging DAST requires an approved window, synthetic authentication environment variables, an exact
allow-listed hostname and `MINDUEL_DAST_APPROVED=YES`:

```text
python tools/security/run_staging_dast.py --release-id <id> \
  --target https://<approved-staging-host> --allowed-host <approved-staging-host>
```

The raw reports, normalisation, gate results and independent approvals are retained. A successful tool
exit alone does not make the Security release gate ready, and missing/not-run evidence fails closed.
