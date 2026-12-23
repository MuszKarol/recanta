"""Client for agents that use Recanta: knowledge search, answer reporting and revocations."""

from ._version import __version__
from .client import RecantaClient
from .errors import RecantaError
from .models import (
    AnswerReceipt,
    ChunkResult,
    Citation,
    Delivery,
    DeliveryChannel,
    Recipient,
    RecipientType,
    Revocation,
    RevocationPage,
    SearchResponse,
    SpaceAccess,
)
from .revocations import CursorStore, FileCursorStore, MemoryCursorStore, RevocationPoller
from .session import AnswerSession, sha256
from .tokens import ClientCredentials, StaticToken, TokenProvider
from .webhooks import SIGNATURE_HEADER, WebhookEvent, verify_webhook

__all__ = [
    "__version__",
    "SIGNATURE_HEADER",
    "AnswerReceipt",
    "AnswerSession",
    "ChunkResult",
    "Citation",
    "ClientCredentials",
    "CursorStore",
    "Delivery",
    "DeliveryChannel",
    "FileCursorStore",
    "MemoryCursorStore",
    "RecantaClient",
    "RecantaError",
    "Recipient",
    "RecipientType",
    "Revocation",
    "RevocationPage",
    "RevocationPoller",
    "SearchResponse",
    "SpaceAccess",
    "StaticToken",
    "TokenProvider",
    "WebhookEvent",
    "sha256",
    "verify_webhook",
]
