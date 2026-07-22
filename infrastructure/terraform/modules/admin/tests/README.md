# Administration-origin module verification

The runners perform Terraform formatting and validation, TFLint, Checkov, OPA policy tests and native
mock-provider plan assertions. Tests reject public addresses, shared identities/tags, world-open ingress,
single-zone placement and missing proxy-only access boundaries. They create no cloud resources.
