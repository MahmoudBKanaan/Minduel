#!/usr/bin/env python3
"""Print one explicitly requested local administrator assertion for manual SPA login."""
from __future__ import annotations

import argparse
import base64
import hashlib
import hmac
import sys

from local_stack import environment


ROLES = (
    "CONTENT_EDITOR", "CONTENT_REVIEWER", "MODERATOR", "TRUST_SAFETY_LEAD",
    "PRIVACY_OPERATOR", "SUPPORT_AGENT", "SYSTEM_ADMINISTRATOR", "SECURITY_AUDITOR",
)
ISSUER = "https://auth.minduel.local/admin"
CONFIRMATION = "PRINT LOCAL ADMIN ASSERTION"


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--role", required=True, choices=ROLES)
    parser.add_argument("--confirm", required=True)
    args = parser.parse_args()
    if args.confirm != CONFIRMATION:
        print("ERROR: confirmation did not match; no assertion was printed", file=sys.stderr)
        return 2
    subject = "local-" + args.role.lower().replace("_", "-")
    key = base64.b64decode(environment()["ADMIN_LOCAL_PROVIDER_KEY"], validate=True)
    assertion = base64.urlsafe_b64encode(
        hmac.new(key, f"{ISSUER}\n{subject}".encode(), hashlib.sha256).digest()
    ).rstrip(b"=").decode("ascii")
    print(f"issuer={ISSUER}")
    print(f"subject={subject}")
    print(f"assertion={assertion}")
    print("LOCAL ONLY: close this terminal after use; do not save the assertion in source or evidence.", file=sys.stderr)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
