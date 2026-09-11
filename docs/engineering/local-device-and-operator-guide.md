# Complete local device and operator guide

This guide is only for the `local` profile and synthetic data. It does not describe a public or
commercial deployment.

## Workstation and stack

Install the pinned tools from `config/local-toolchain.yaml`, including GNU Make, then run an
elevated terminal for the one-time resolver and trust-store changes:

```sh
make local-bootstrap
make local-build
make local-up
make local-status
```

Use `ARGS="--profile lan --lan-ip 192.168.x.y"` with `local-bootstrap` and `local-up` for physical
devices. Ports 8080 and 8081 are not used. The supported endpoints are printed by `local-status`.

## Two Android emulators

1. In Android Studio Device Manager create two independent Android 36 AVDs using the pinned
   Google APIs Play Store x86_64 image. Give them distinct names such as `MinduelA` and `MinduelB`.
2. Cold-boot both and verify two `device` entries with `adb devices -l`. A device shown as
   `offline` or `unauthorized` is not usable.
3. Build with `make local-build`, then install the same
   `productionStandardLayoutLocalReviewDebug` APK on each device. The application ID is
   `com.minduel.review`.
4. The emulator profile advertises the workstation as `10.0.2.2`. Do not substitute Docker
   `172.x` addresses in client configuration.

## Physical devices over USB/LAN

1. Connect two devices, enable Developer options and USB debugging, accept each workstation RSA
   prompt, and verify both serials using `adb devices -l`.
2. Use the LAN bootstrap profile with the workstation's stable private IPv4 address. Disable VPNs
   or guest-Wi-Fi isolation that prevents device-to-workstation traffic.
3. Configure the LAN/router DNS resolver so `api`, `admin`, `livekit`, `turn`, and
   `grafana.minduel.local` resolve to that private address. Verify from each device before testing;
   the Windows hosts file affects only the workstation.
4. Build/install `productionStandardLayoutLocalLanReviewDebug` (`com.minduel.lan`). Open TCP
   80/443/7880/7881/3478/5349 and UDP 3478/7882/49160-49200 only on the trusted local network.

## Local CA installation

`local-bootstrap` generates a disposable CA under ignored `build/local-tls` and trusts it for the
current workstation user. For each Android device:

```powershell
powershell -File scripts/trust-local-ca.ps1 -AndroidSerial <adb-serial>
```

The script copies the CA to Downloads. On the device choose Settings → Security → Encryption &
credentials → Install a certificate → CA certificate and select `minduel-local-ca.crt`. A rooted
AOSP emulator may use `-InstallOnRootedEmulator`. Never install this CA on a personal/production
device or reuse it outside this repository. If certificates rotate, remove the old Minduel CA and
install the new one.

## Microphone and audio

Minduel requests microphone access only after a visible join/audio action. Grant it in the Android
permission dialog, or for a dedicated test device use:

```sh
adb -s <serial> shell pm grant com.minduel.review android.permission.RECORD_AUDIO
```

Repeat with `com.minduel.lan` for the LAN build. Confirm the system microphone privacy toggle is
enabled, no other application holds exclusive audio focus, and Bluetooth/headset routing is stable.
The local stack never records, transcribes, or stores audio.

## Two-client execution

Keep both screens unlocked and run:

```sh
make local-test
```

The command does not reset data. It verifies source policy and stack readiness, then runs live REST,
WebSocket, self-hosted LiveKit/Coturn, admin Playwright, and two-device Android scenarios. Android
automation requires exactly two authorized device serials. Failure evidence is written beneath
`build/evidence/local-test` without audio content.

## Magic-link mail retrieval

Mail is captured locally at `http://127.0.0.1:8025/`; nothing is delivered externally. Request the
link in either app, open Mailpit, select the message for that synthetic address, and open/copy the
Minduel link. For a device that does not automatically handle the link:

```sh
adb -s <serial> shell am start -a android.intent.action.VIEW -d "<copied-local-magic-link>"
```

The automated runner queries `/api/v1/messages`, selects the exact recipient, reads the individual
message, and passes only the token to that client's flow. Do not paste tokens into logs or evidence.

## Administrator login and step-up

Open `https://admin.minduel.local/`. The issuer is
`https://auth.minduel.local/admin`; role subjects are printed by `make local-status`. Generate one
manual local assertion only when needed:

```sh
python3 scripts/local_admin_assertion.py --role CONTENT_EDITOR --confirm "PRINT LOCAL ADMIN ASSERTION"
```

Paste issuer, subject, and assertion into the login form. Use a different reviewer identity for
two-person approval. High-risk operations request the same identity fields again for server-verified
step-up. Assertions are local credentials: never commit, screenshot, or store them.

## Backup, stop, reset, and troubleshooting

```sh
make local-backup
make local-restore-smoke
make local-stop
make local-reset CONFIRM="RESET MINDUEL LOCAL"
```

`local-stop` preserves named volumes. Reset is destructive, rotates ignored secrets after deletion,
remigrates, reseeds, and restarts. A restored smoke database always uses a fresh temporary volume.

Troubleshooting sequence:

1. Run `make local-status`, then `make local-logs COMPONENT=backend ARGS="--since 10m"`.
2. If names fail, verify the hosts/router DNS mappings and flush the workstation/device DNS cache.
3. If TLS fails, compare the installed CA with `build/local-tls/ca.crt`; reinstall after rotation.
4. If a device is unauthorized, revoke USB debugging authorizations, reconnect, and accept the RSA
   dialog. If only media fails, check UDP firewall rules, TURN ports, microphone permission, and
   `livekit`/`coturn` filtered logs.
5. If authentication mail is absent, check Mailpit and backend SMTP logs. If admin login fails,
   regenerate the assertion for the exact printed subject and ensure the local stack was reseeded.
6. Never repair state with manual SQL. Use backup/restore smoke or the confirmed reset command.
