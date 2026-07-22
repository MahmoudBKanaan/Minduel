# Application module verification

The runners perform Terraform formatting and validation, TFLint, Checkov, OPA policy tests and native
mock-provider plan assertions. Tests reject public IPs, mutable images, single-zone placement, weak
Shielded VM settings, fewer than two replicas, secret-like Terraform environment values and disruptive
updates. They create no cloud resources.
