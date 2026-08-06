# Minduel regional HTTPS edge module

Creates a DNSSEC-enabled public Cloud DNS zone, regional Google-managed certificate with DNS
authorization, regional external managed HTTPS load balancer, readiness health check, fault-domain
separated backends, full request logging, a restricted TLS 1.2+ policy, regional Cloud Armor WAF,
adaptive L7 DDoS protection, bounded IP/bot rate-based bans and the public A record. The reviewed
control values are documented in `config/ddos/dns-edge.yaml`.

Origins remain private: backend groups are referenced by private instance-group/NEG links and must carry
the network module's backend target tag, whose firewall rules accept only the regional proxy-only subnet
and Google health checks. No backend, metrics, database, Redis or administration port is exposed here.

Cloud Armor preview defaults to false. Any WAF exclusion requires a reviewed security change and evidence.
Emergency CIDR denies are empty by default and are limited to 64 valid CIDRs; production changes must
carry an incident identifier, authorised approver and expiry in the deployment evidence.
The caller provides a regional MIG spanning at least two zones, or equivalent fault-domain-separated
backend groups. Certificate private keys never enter Terraform
state because Certificate Manager performs managed issuance through DNS authorization.

The domain's registrar must delegate the returned Cloud DNS name servers before certificate issuance can
complete. DNS, certificate and load-balancer readiness are deployment gates, not unit-test assumptions.
