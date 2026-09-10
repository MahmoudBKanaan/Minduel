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

## Android Studio sync and Gradle's Groovy sources

Studio resolves the source archives and module metadata for Groovy libraries bundled
with the Gradle distribution. APK builds do not necessarily request these files.
An incomplete checksum inventory can therefore pass a build but fail Studio sync,
one Groovy module at a time. This is not a reason to disable strict verification.

For Gradle 9.5.1, the inventory covers the sources, `.module`, and POM files for all
11 bundled Groovy 4.0.29 modules. Their SHA-256 values were checked against the
published checksums under
`https://repo.maven.apache.org/maven2/org/apache/groovy/<module>/4.0.29/`.
The corresponding cached files were also compared with the upstream artifacts.
Studio additionally requests source, sample, and Javadoc archives for application
and test dependencies, including older transitive versions selected by individual
test configurations. The archives reported during the September 2026 sync repair
were compared with Google Maven, Maven Central, or the configured JitPack repository's artifacts and published checksums
before recording their SHA-256 values. For older artifacts that publish SHA-1 only,
the local cached artifact was also compared with the independently downloaded
upstream file. Dependency versions and verification trust settings were unchanged.
The JitPack attachment is AudioSwitch at the existing pinned commit
`039a35aefab7747c557242fa216c9ea11743b604`; it uses the repository already restricted
to `com.github.davidliu` in the project settings.

After a Gradle upgrade or a source-metadata repair, exercise Studio's source
resolution in addition to the normal build checks. From `android/`, run:

```powershell
.\gradlew.bat --dependency-verification strict -I ..\scripts\verify-android-studio-dependencies.init.gradle verifyAndroidStudioGroovySources verifyAndroidStudioJavadocs
```

This check discovers the Groovy version and module list from the running Gradle
distribution and resolves each source artifact through Gradle's verification
pipeline. It does not generate checksums or change verification settings.

The Javadoc check also resolves every Javadoc coordinate already recorded in the
verification file. These checks complement a complete Android Studio sync: Studio
can request additional source/sample variants, and one failed resolution can hide
later attachment requests. After repairing a report, rerun Studio sync until it
reports success; do not treat a passing APK build as proof that IDE sync will pass.
