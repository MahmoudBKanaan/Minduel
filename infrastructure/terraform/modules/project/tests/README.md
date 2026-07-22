# Project module verification

`run.sh` and `run.ps1` perform formatting, offline-backend initialization, validation, TFLint,
Checkov, OPA policy tests and native Terraform plan assertions. CI must pin Terraform 1.15.5,
Google provider 7.39.0 and approved scanner versions, use an isolated plugin cache, and retain outputs
under the release evidence path. These tests use mocked provider data and create no cloud resources.
