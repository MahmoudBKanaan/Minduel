# Minduel regional network module

Creates a custom-mode regional VPC, private workload subnets with Private Google Access and flow logs,
a dedicated regional proxy-only subnet, highly available static Cloud NAT addresses, logged ingress
firewall rules, Private Service Access, and restricted private DNS paths for Google APIs.

The default region is `me-central2`, the Saudi deployment baseline. A different region requires the
approved residency/latency/transfer decision. Workloads receive no public addresses; callers must attach
the returned private subnets and required backend tags. The module allows only proxy, health-check and
explicit internal ingress, with a logged catch-all deny. IAP SSH is opt-in.

CIDRs must be non-overlapping and allocated by the environment IPAM plan; this is asserted in policy and
plan tests. Private Service Access consumes a separately reserved peering range. The edge module consumes
the proxy-only subnet and network outputs.
