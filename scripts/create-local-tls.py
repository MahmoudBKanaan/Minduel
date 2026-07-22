#!/usr/bin/env python3
"""Generate disposable localhost TLS material for Minduel local development only."""
from __future__ import annotations

import argparse
import os
import shutil
import subprocess
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "build" / "local-tls"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--force", action="store_true", help="replace existing local certificates")
    args = parser.parse_args()
    certificate = OUTPUT / "tls.crt"
    private_key = OUTPUT / "tls.key"
    if certificate.exists() or private_key.exists():
        if not args.force:
            print(f"Local TLS material already exists under {OUTPUT}")
            return 0
    openssl = shutil.which("openssl")
    if openssl is None:
        raise SystemExit("OpenSSL is required to generate local TLS certificates")
    OUTPUT.mkdir(parents=True, exist_ok=True)
    subprocess.run(
        [
            openssl,
            "req",
            "-x509",
            "-newkey",
            "rsa:3072",
            "-sha256",
            "-nodes",
            "-days",
            "30",
            "-subj",
            "/CN=localhost/O=Minduel Local Development Only",
            "-addext",
            "subjectAltName=DNS:localhost,IP:127.0.0.1,IP:::1",
            "-addext",
            "keyUsage=digitalSignature,keyEncipherment",
            "-addext",
            "extendedKeyUsage=serverAuth",
            "-keyout",
            str(private_key),
            "-out",
            str(certificate),
        ],
        check=True,
    )
    if os.name != "nt":
        private_key.chmod(0o600)
        certificate.chmod(0o644)
    (OUTPUT / "LOCAL_ONLY.txt").write_text(
        "Disposable Minduel local-development TLS material. Never deploy or reuse it.\n",
        encoding="utf-8",
    )
    print(f"Generated disposable local TLS certificate under {OUTPUT}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
