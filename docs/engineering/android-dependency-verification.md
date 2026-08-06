# Android Dependency-Verification Review

`android/gradle/verification-metadata.xml` is a reviewed security input, not disposable build output. Normal builds run with `org.gradle.dependency.verification=strict` and must never auto-regenerate or weaken it.

## Review-only update procedure

1. Start from a clean worktree on a dedicated dependency-upgrade branch and approve the requested coordinates in `config/versions.yaml` and `android/gradle/libs.versions.toml`.
2. Review upstream release notes, repository provenance, signatures, and published checksums before resolving the artifacts.
3. Generate the smallest candidate diff from `android/` with `./gradlew --write-verification-metadata sha256 --refresh-dependencies help`. Never use this option in ordinary bootstrap, build, test, or CI commands.
4. Inspect every added component, artifact, trusted key, ignored key, and checksum. Generated checksums are observations, not proof that an artifact is trustworthy; reconcile them against an independent upstream source where one exists.
5. Reject unexpected repository, coordinate, artifact, checksum, signature, or key changes. Do not bulk-replace the metadata file.
6. Run `./gradlew --dependency-verification strict projects`, build-logic tests, Android unit tests, and repository policy tests with generation flags removed.
7. Require dependency-owner and security review of the metadata diff. Record the upstream evidence and reviewer identities in the pull request.

The checked-in file must retain strict metadata verification and at least one SHA-256 checksum for every resolved artifact. CI consumes it read-only.
