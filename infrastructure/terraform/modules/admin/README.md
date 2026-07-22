# Minduel administration web origin module

Creates a separate private, regional, multi-zone MIG for the administration web container. It uses a
dedicated subnet, target tag and service account and has no public IP. Firewall rules admit only the
regional managed-proxy subnet and Google health checks to the single origin port. This module does not
share the participant backend identity or origin tag.

The container and OS image are immutable, disks use CMEK, and Shielded VM/OS Login controls are enabled.
The public administration hostname, Cloud Armor policy, OIDC/step-up enforcement and separate HTTPS edge
must be composed by the environment root. Direct origin access, participant cookies and public SSH are
outside the module and forbidden.
