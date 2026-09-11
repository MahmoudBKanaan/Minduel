#!/usr/bin/env sh
set -eu

usage() {
  echo "usage: verify-empty-folder-build.sh <repository-url> <signed-tag> <expected-commit-sha> <expected-source-tar-sha256>" >&2
  exit 2
}

[ "$#" -eq 4 ] || usage
REPOSITORY_URL=$1
RELEASE_TAG=$2
EXPECTED_COMMIT=$3
EXPECTED_ARCHIVE_SHA256=$4

printf '%s' "$RELEASE_TAG" | grep -Eq '^v[0-9]+\.[0-9]+\.[0-9]+(-[0-9A-Za-z.-]+)?$' || usage
printf '%s' "$EXPECTED_COMMIT" | grep -Eq '^[0-9a-f]{40}$' || usage
printf '%s' "$EXPECTED_ARCHIVE_SHA256" | grep -Eq '^[0-9a-f]{64}$' || usage

for prerequisite in git sha256sum java node pnpm python terraform; do
  command -v "$prerequisite" >/dev/null 2>&1 || {
    echo "ERROR: documented prerequisite is unavailable: $prerequisite" >&2
    exit 1
  }
done

WORK_DIRECTORY=$(mktemp -d "${TMPDIR:-/tmp}/minduel-empty-build.XXXXXX")
cleanup() {
  rm -rf -- "$WORK_DIRECTORY"
}
trap cleanup EXIT HUP INT TERM

git clone --no-checkout --filter=blob:none -- "$REPOSITORY_URL" "$WORK_DIRECTORY/repository"
cd "$WORK_DIRECTORY/repository"
git fetch --force --tags origin "refs/tags/$RELEASE_TAG:refs/tags/$RELEASE_TAG"
git tag -v "$RELEASE_TAG"
ACTUAL_COMMIT=$(git rev-parse "$RELEASE_TAG^{commit}")
[ "$ACTUAL_COMMIT" = "$EXPECTED_COMMIT" ] || {
  echo "ERROR: signed tag does not resolve to the expected commit" >&2
  exit 1
}
git checkout --detach "$ACTUAL_COMMIT"
git fsck --full

git archive --format=tar "$RELEASE_TAG" > "$WORK_DIRECTORY/source.tar"
printf '%s  %s\n' "$EXPECTED_ARCHIVE_SHA256" "$WORK_DIRECTORY/source.tar" | sha256sum --check --strict -

# Resolve project dependencies only through the repository's pinned lockfiles and wrappers.
python tools/dependencies/validate_versions.py
pnpm --dir admin-web install --frozen-lockfile
(cd backend && ./mvnw --batch-mode dependency:go-offline)
(cd android && ./gradlew --no-daemon dependencies)

./scripts/bootstrap.sh
./scripts/build-all.sh
./scripts/lint-all.sh

# Unit suites only; integration, DAST and deployment require their dedicated controlled environments.
python -m pytest tests tools/traceability tools/release tools/policy tools/evidence tools/containers
(cd backend && ./mvnw --batch-mode test)
(cd android && ./gradlew --no-daemon test)
pnpm --dir admin-web test
