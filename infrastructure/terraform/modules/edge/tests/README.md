# Edge module verification

The cross-platform runners execute Terraform formatting and validation, TFLint, Checkov, OPA plan-policy
tests and native mocked-provider plan assertions. The suite rejects non-HTTPS exposure, absent Cloud Armor,
self-managed private keys in Terraform state, missing DNSSEC, proxy-only frontend misuse and inadequate
regional backend attachment. It creates no cloud resources.
