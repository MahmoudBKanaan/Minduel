SHELL := /bin/sh

.PHONY: bootstrap build test lint scan ci ci-quick verify-local-source local-up local-down local-reset local-db-backup local-db-restore-test phase-4-accept release-verify

bootstrap:
	./scripts/bootstrap.sh

build:
	./scripts/build-all.sh

test:
	./scripts/test-all.sh

lint:
	./scripts/lint-all.sh

scan:
	./scripts/scan-all.sh

ci:
	sh ./scripts/local-ci.sh --profile full

ci-quick:
	sh ./scripts/local-ci.sh --profile quick

verify-local-source:
	./scripts/verify-local-source.sh

local-db-backup:
	python3 scripts/local_database.py backup

local-db-restore-test:
	@test -n "$(DUMP)" || (echo "DUMP=/absolute/path/to/backup.dump is required" >&2; exit 2)
	python3 scripts/local_database.py restore-test --input "$(DUMP)"

phase-4-accept:
	python3 scripts/local_database.py acceptance

local-up:
	./scripts/start-local.sh

local-down:
	./scripts/stop-local.sh

local-reset:
	./scripts/reset-local.sh

release-verify:
	@test -n "$(RELEASE_ID)" || (echo "RELEASE_ID is required" >&2; exit 2)
	./scripts/verify-release.sh "$(RELEASE_ID)"
