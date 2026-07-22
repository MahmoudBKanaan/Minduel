# Network module verification

The cross-platform runners execute format checking, validation, TFLint, Checkov, OPA plan-policy tests
and Terraform mocked-provider plan assertions. The assertions reject auto networks, public workload
paths, absent Private Google Access, unlogged NAT, missing proxy-only/private-service paths and open
ingress. They create no cloud resources and must retain CI output as release evidence.
