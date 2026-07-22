# Container verification

`verify-images.sh` is the opt-in release-candidate plan for backlog items 2003, 2005, 2007 and 2009. It requires six
digest-pinned base image references and four writable registry destinations. It builds and pushes provenance
and SBOM attestations, resolves immutable output digests, fails on high/critical OS or application findings,
generates CycloneDX SBOM files, checks numeric users and read-only compatibility, and signs/verifies all four
digests with cosign. The script and its contract tests were added but not executed.
