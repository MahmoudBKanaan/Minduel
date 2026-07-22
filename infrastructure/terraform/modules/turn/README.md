# Regional coturn module

Deploys a regional coturn VM group behind dedicated static UDP and TLS addresses. It enables authenticated
allocations only, UDP preference, TURN/TLS fallback, a narrow relay range, per-user and aggregate quotas,
bandwidth bounds, stale nonces, hardened TLS and load-balancer health checks. Credentials and private keys
are fetched from Secret Manager and do not enter Terraform state. Release approval requires measured relay
capacity, failover, abuse, credential-rotation and regional latency evidence.
