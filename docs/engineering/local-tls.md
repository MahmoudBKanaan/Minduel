# Local TLS certificates

Run `py -3 scripts/create-local-tls.py` before starting the local stack. The script creates a disposable RSA-3072 development CA (365 days) and a CA-signed server certificate (30 days) under the ignored `build/local-tls/` directory. The server certificate covers `api.minduel.local`, `admin.minduel.local`, `livekit.minduel.local`, `turn.minduel.local`, `localhost`, `127.0.0.1`, and `::1`. `--force` explicitly rotates the CA and server certificate.

From an elevated PowerShell window, configure the stable local names once:

```powershell
./scripts/configure-local-hosts.ps1
```

For the LAN profile, pass the exact private IPv4 address also supplied to `create_local_env.py --lan-ip`; emulator-only use keeps the default `127.0.0.1` mapping:

```powershell
./scripts/configure-local-hosts.ps1 -Address 192.168.1.50
```

Trust the generated CA for the current Windows user (and Chrome/Edge, which use the Windows certificate store):

```powershell
./scripts/trust-local-ca.ps1
```

Firefox installations using their own certificate store must import `build/local-tls/ca.crt` or enable enterprise roots. Never import `ca.key` anywhere.

For each Android device used for acceptance, map the four names to the development host through controlled local DNS. An AOSP emulator can instead use a rooted `/system/etc/hosts` mapping to `10.0.2.2`. Copy the CA to a device and follow the Android CA-install prompt with:

```powershell
./scripts/trust-local-ca.ps1 -AndroidSerial emulator-5554
```

For a disposable rooted AOSP emulator, automated system-store installation is available:

```powershell
./scripts/trust-local-ca.ps1 -AndroidSerial emulator-5554 -InstallOnRootedEmulator
```

The `localReview` Android build forbids cleartext and trusts user-installed certificates; the ordinary `debug` build remains the clearly isolated emulator-only HTTP profile.

These certificates and keys are disposable development credentials. They MUST NOT be copied to staging or production, trusted outside a development machine/device, committed, shared, or reused. Rotating the CA requires removing the old CA from every trust store. Staging and production certificates come only from the approved secrets and certificate-management service.
