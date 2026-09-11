# Expired local certificate

## Detect and diagnose

Run `openssl x509 -in build/local-tls/tls.crt -noout -subject -issuer -dates -ext subjectAltName`.
Confirm system time is correct and the requested hostname is present. Browser, Android, LiveKit,
and TURN TLS failures occurring together usually indicate an expired or untrusted local CA.

## Recover

Run `python scripts/create-local-tls.py --force`, then restart TLS consumers with
`docker restart minduel-local-reverse-proxy-1 minduel-local-coturn-1`. The force operation rotates
the disposable local CA, so remove the old CA and trust `build/local-tls/ca.crt` again in the
development browser and both Android test devices. Never reuse this CA outside local development.

## Verify

Run `python scripts/local_stack.py status --strict`, open the API/admin origins without certificate
warnings, connect LiveKit over WSS, and validate TURN/TLS on port 5349.
