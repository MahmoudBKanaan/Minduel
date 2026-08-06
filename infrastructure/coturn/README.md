# coturn runtime image

The wrapper uses the official coturn `4.17.0-r0` multi-platform digest and runs as numeric user
`65532:65532`. The baked configuration enables long-term shared-secret authentication, bounded relay
ports, quotas, stale nonces and peer-abuse protections. Deployment supplies the rotating
`static-auth-secret`, public addresses and TLS certificate/key paths without baking secrets into the
image.

Run with a read-only root filesystem, all capabilities dropped, `no-new-privileges` and a small `/tmp`
tmpfs. `tools/containers/verify-images.sh` performs the release build, scan, SBOM, runtime and signing
gates.
