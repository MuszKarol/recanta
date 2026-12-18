from __future__ import annotations

import hashlib
import hmac
import json
import time
from collections.abc import Sequence
from dataclasses import dataclass

from .errors import RecantaError
from .models import Revocation

SIGNATURE_HEADER = "Recanta-Signature"
INVALID_SIGNATURE = "INVALID_SIGNATURE"
_MAX_TIMESTAMP_DIGITS = 12


@dataclass(frozen=True)
class WebhookEvent:
    """A verified webhook; ``delivery_id`` stays the same across retries, so it can deduplicate."""

    event: str
    delivery_id: str
    revocation: Revocation


def verify_webhook(
    body: str | bytes,
    signature_header: str | None,
    secrets: str | Sequence[str],
    *,
    tolerance: float = 300,
    now: float | None = None,
) -> WebhookEvent:
    """Check the ``Recanta-Signature`` header against the raw body and parse it.

    Pass both secrets while rotating. Raises ``RecantaError`` with code ``INVALID_SIGNATURE``.
    """
    keys = [secrets] if isinstance(secrets, str) else list(secrets)
    if not keys:
        raise ValueError("At least one webhook secret is needed")
    raw = body.encode() if isinstance(body, str) else body
    timestamp: int | None = None
    signatures: list[str] = []
    for part in (signature_header or "").split(","):
        key, sep, value = part.strip().partition("=")
        if not sep:
            continue
        if key == "t" and value.isascii() and value.isdigit() and len(value) <= _MAX_TIMESTAMP_DIGITS:
            timestamp = int(value)
        elif key == "v1":
            signatures.append(value)
    if timestamp is None or not signatures:
        raise _invalid("Malformed signature header")
    current = time.time() if now is None else now
    if abs(current - timestamp) > tolerance:
        raise _invalid("Signature timestamp outside the tolerance")
    signed = str(timestamp).encode() + b"." + raw
    expected = [hmac.new(k.encode(), signed, hashlib.sha256).hexdigest() for k in keys]
    if not any(hmac.compare_digest(e, s) for e in expected for s in signatures):
        raise _invalid("No signature matches")
    data = json.loads(raw)
    revocation = dict(data["revocation"])
    revocation.setdefault("status", "ISSUED")
    return WebhookEvent(data["event"], data["deliveryId"], Revocation.from_json(revocation))


def _invalid(message: str) -> RecantaError:
    return RecantaError(message, status=401, code=INVALID_SIGNATURE)
