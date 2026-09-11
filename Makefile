SHELL := /bin/sh

.PHONY: bootstrap build test lint scan ci ci-quick verify-local-source local-bootstrap local-build local-up local-stop local-down local-status local-logs local-reset local-test local-backup local-restore-smoke local-clean-clone-test local-readiness-evidence local-two-device-acceptance local-acceptance android-e2e-local extended-e2e-local accessibility-e2e-local security-negative-local capacity-local soak-local phase-13-accept local-db-backup local-db-restore-test phase-4-accept release-verify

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

local-bootstrap:
	python3 scripts/local_bootstrap.py $(ARGS)

local-build:
	python3 scripts/local_build.py

local-db-backup:
	python3 scripts/local_database.py backup

local-db-restore-test:
	@test -n "$(DUMP)" || (echo "DUMP=/absolute/path/to/backup.dump is required" >&2; exit 2)
	python3 scripts/local_database.py restore-test --input "$(DUMP)"

phase-4-accept:
	python3 scripts/local_database.py acceptance

local-up:
	python3 scripts/local_stack.py start $(ARGS)

local-stop:
	python3 scripts/local_stack.py stop

local-down:
	@echo "Deprecated: use 'make local-stop'."
	python3 scripts/local_stack.py stop

local-status:
	python3 scripts/local_stack.py status

local-logs:
	python3 scripts/local_logs.py $(COMPONENT) $(ARGS)

local-reset:
	python3 scripts/local_stack.py reset --confirm "$(CONFIRM)"

local-test:
	python3 scripts/local_test.py

local-backup:
	python3 scripts/local_database.py backup $(if $(OUTPUT),--output "$(OUTPUT)",)

local-restore-smoke:
	python3 scripts/local_database.py restore-smoke $(if $(DUMP),--input "$(DUMP)",)

local-clean-clone-test:
	python3 scripts/run_clean_clone_readiness.py --include-working-tree --confirm "TEST CURRENT MINDUEL CANDIDATE"

local-readiness-evidence:
	python3 scripts/local_readiness_evidence.py $(ARGS)

local-two-device-acceptance:
	python3 scripts/manual_two_device_acceptance.py --confirm "RUN MINDUEL TWO DEVICE ACCEPTANCE" $(ARGS)

local-acceptance:
	python3 scripts/local_acceptance.py --confirm "RESET MINDUEL LOCAL"

accessibility-e2e-local:
	python3 scripts/run_accessibility_e2e.py

security-negative-local:
	python3 scripts/run_local_security_negative.py

capacity-local:
	python3 scripts/run_local_capacity.py --confirm "RUN MINDUEL LOCAL LOAD"

soak-local:
	python3 scripts/run_local_soak.py --confirm "RUN MINDUEL MULTI HOUR SOAK"

phase-13-accept:
	python3 scripts/phase13_acceptance.py --confirm "RESET AND RUN MINDUEL PHASE 13"

android-e2e-local:
	python3 scripts/run_android_e2e.py --build --scenario first-run-en --scenario competition-match --scenario ten-round-all-fair --scenario random-match

extended-e2e-local:
	python3 scripts/run_extended_e2e.py --scenario three-strike --scenario five-strike --scenario double-disqualification --scenario tie --scenario zero-score --scenario maximum-score --scenario duplicate-command --scenario timeout --scenario progression-cap --scenario audio-e2e

release-verify:
	@test -n "$(RELEASE_ID)" || (echo "RELEASE_ID is required" >&2; exit 2)
	./scripts/verify-release.sh "$(RELEASE_ID)"
