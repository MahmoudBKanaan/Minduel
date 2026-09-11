#!/usr/bin/env python3
"""Generate a disposable local CA and Minduel service certificate."""
from __future__ import annotations

import argparse
import os
import shutil
import subprocess
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "build" / "local-tls"
ANDROID_RESOURCES = ROOT / "build" / "local-android-res" / "raw"
GENERATED_FILES = (
    "ca.crt",
    "ca.key",
    "ca.srl",
    "server.csr",
    "server.ext",
    "tls.crt",
    "tls.key",
    "LOCAL_ONLY.txt",
)


def run(openssl: str, *arguments: str) -> None:
    subprocess.run([openssl, *arguments], check=True)


def sync_android_ca() -> None:
    """Expose only the public CA to the debuggable physical-device source set."""
    ANDROID_RESOURCES.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(OUTPUT / "ca.crt", ANDROID_RESOURCES / "minduel_local_ca.crt")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--force", action="store_true", help="replace existing local certificates")
    args = parser.parse_args()
    openssl = shutil.which("openssl")
    if openssl is None:
        raise SystemExit("OpenSSL is required to generate local TLS certificates")
    required = [OUTPUT / name for name in ("ca.crt", "ca.key", "tls.crt", "tls.key")]
    existing = [path for path in required if path.exists()]
    if existing and not args.force:
        if len(existing) == len(required):
            check = subprocess.run(
                [openssl, "x509", "-in", str(OUTPUT / "tls.crt"), "-noout", "-checkend", "86400", "-ext", "subjectAltName"],
                capture_output=True, text=True, check=False,
            )
            required_names = (
                "api.minduel.local", "admin.minduel.local", "livekit.minduel.local",
                "turn.minduel.local", "grafana.minduel.local",
            )
            if check.returncode == 0 and all(name in check.stdout for name in required_names):
                sync_android_ca()
                print(f"Local CA and TLS material already exist under {OUTPUT}")
                return 0
            print("Existing local certificate is expired or lacks required service names; rotating it.")
            args.force = True
        else:
            raise SystemExit(f"Partial TLS material exists under {OUTPUT}; rerun with --force")
    OUTPUT.mkdir(parents=True, exist_ok=True)
    if args.force:
        for name in GENERATED_FILES:
            (OUTPUT / name).unlink(missing_ok=True)

    ca_certificate = OUTPUT / "ca.crt"
    ca_private_key = OUTPUT / "ca.key"
    certificate = OUTPUT / "tls.crt"
    private_key = OUTPUT / "tls.key"
    request = OUTPUT / "server.csr"
    extensions = OUTPUT / "server.ext"

    run(openssl, "genrsa", "-out", str(ca_private_key), "3072")
    run(
        openssl,
        "req", "-x509", "-new", "-sha256", "-days", "365",
        "-key", str(ca_private_key),
        "-subj", "/CN=Minduel Local Development CA/O=Minduel Local Development Only",
        "-addext", "basicConstraints=critical,CA:TRUE,pathlen:0",
        "-addext", "keyUsage=critical,keyCertSign,cRLSign",
        "-out", str(ca_certificate),
    )
    run(
        openssl,
        "req", "-new", "-newkey", "rsa:3072", "-nodes", "-sha256",
        "-keyout", str(private_key),
        "-subj", "/CN=api.minduel.local/O=Minduel Local Development Only",
        "-out", str(request),
    )
    extensions.write_text(
        "basicConstraints=critical,CA:FALSE\n"
        "keyUsage=critical,digitalSignature,keyEncipherment\n"
        "extendedKeyUsage=serverAuth\n"
        "subjectAltName=DNS:api.minduel.local,DNS:admin.minduel.local,"
        "DNS:livekit.minduel.local,DNS:turn.minduel.local,DNS:grafana.minduel.local,DNS:localhost,"
        "IP:127.0.0.1,IP:::1\n",
        encoding="ascii",
    )
    run(
        openssl,
        "x509", "-req", "-sha256", "-days", "30",
        "-in", str(request),
        "-CA", str(ca_certificate),
        "-CAkey", str(ca_private_key),
        "-CAcreateserial",
        "-extfile", str(extensions),
        "-out", str(certificate),
    )
    request.unlink(missing_ok=True)
    extensions.unlink(missing_ok=True)
    (OUTPUT / "ca.srl").unlink(missing_ok=True)
    if os.name != "nt":
        private_key.chmod(0o600)
        ca_private_key.chmod(0o600)
        certificate.chmod(0o644)
        ca_certificate.chmod(0o644)
    (OUTPUT / "LOCAL_ONLY.txt").write_text(
        "Disposable Minduel local-development TLS material. Never deploy or reuse it.\n",
        encoding="utf-8",
    )
    sync_android_ca()
    print(f"Generated disposable local CA and service certificate under {OUTPUT}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
