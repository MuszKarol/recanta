from __future__ import annotations

from dataclasses import dataclass, field
from datetime import datetime
from enum import Enum
from typing import Any


class RecipientType(str, Enum):
    USER = "USER"
    AGENT = "AGENT"
    EXTERNAL = "EXTERNAL"


class DeliveryChannel(str, Enum):
    CHAT = "CHAT"
    EMAIL = "EMAIL"
    TICKET = "TICKET"
    DOCUMENT = "DOCUMENT"
    SLACK = "SLACK"
    TEAMS = "TEAMS"
    API = "API"
    OTHER = "OTHER"


def _instant(value: str | None) -> datetime | None:
    return None if value is None else datetime.fromisoformat(value.replace("Z", "+00:00"))


def _iso(value: datetime) -> str:
    return value.isoformat().replace("+00:00", "Z")


@dataclass(frozen=True)
class Citation:
    document_id: str
    version_id: str
    chunk_id: str
    space_id: str
    title: str
    catalog_url: str

    @classmethod
    def from_json(cls, data: dict[str, Any]) -> Citation:
        return cls(
            document_id=data["documentId"],
            version_id=data["versionId"],
            chunk_id=data["chunkId"],
            space_id=data["spaceId"],
            title=data.get("title", ""),
            catalog_url=data.get("catalogUrl", ""),
        )


@dataclass(frozen=True)
class ChunkResult:
    content: str
    citation: Citation
    score: float
    classification: int

    @classmethod
    def from_json(cls, data: dict[str, Any]) -> ChunkResult:
        return cls(
            content=data["content"],
            citation=Citation.from_json(data["citation"]),
            score=float(data.get("score", 0.0)),
            classification=int(data.get("classification", 0)),
        )


@dataclass(frozen=True)
class SearchResponse:
    request_id: str
    results: list[ChunkResult]

    @classmethod
    def from_json(cls, data: dict[str, Any]) -> SearchResponse:
        return cls(data["requestId"], [ChunkResult.from_json(r) for r in data.get("results", [])])


@dataclass(frozen=True)
class SpaceAccess:
    space_id: str
    max_classification: int


@dataclass(frozen=True)
class Recipient:
    subject_id: str
    type: RecipientType = RecipientType.USER

    @classmethod
    def user(cls, subject_id: str) -> Recipient:
        return cls(subject_id, RecipientType.USER)

    @classmethod
    def external(cls, address: str) -> Recipient:
        return cls(address, RecipientType.EXTERNAL)

    def to_json(self) -> dict[str, Any]:
        return {"subjectId": self.subject_id, "type": self.type.value}


@dataclass(frozen=True)
class Delivery:
    """Where an answer went after the chat, such as a ticket or an email."""

    channel: DeliveryChannel
    target: str
    recipient_id: str
    delivered_at: datetime | None = None

    def to_json(self) -> dict[str, Any]:
        return {
            "channel": self.channel.value,
            "target": self.target,
            "recipientId": self.recipient_id,
            "deliveredAt": None if self.delivered_at is None else _iso(self.delivered_at),
        }


@dataclass(frozen=True)
class AnswerReceipt:
    answer_id: str
    receipt: str
    citation_outside_retrieval: bool
    content_stored: bool = False

    @classmethod
    def from_json(cls, data: dict[str, Any]) -> AnswerReceipt:
        return cls(
            data["answerId"],
            data["receipt"],
            bool(data.get("citationOutsideRetrieval", False)),
            bool(data.get("contentStored", False)),
        )


@dataclass(frozen=True)
class Revocation:
    """Knowledge the agent must remove, then acknowledge before ``ack_deadline``."""

    revocation_id: str
    recall_id: str
    agent_id: str
    type: str
    severity: str
    document_id: str
    issued_at: datetime
    ack_deadline: datetime
    status: str
    version_ids: list[str] = field(default_factory=list)
    chunk_ids: list[str] = field(default_factory=list)
    replacement_version_id: str | None = None
    acked_at: datetime | None = None
    removed_count: int | None = None

    @property
    def acknowledged(self) -> bool:
        return self.status == "ACKED"

    @classmethod
    def from_json(cls, data: dict[str, Any]) -> Revocation:
        return cls(
            revocation_id=data["revocationId"],
            recall_id=data["recallId"],
            agent_id=data["agentId"],
            type=data["type"],
            severity=data["severity"],
            document_id=data["documentId"],
            issued_at=_instant(data["issuedAt"]),  # type: ignore[arg-type]
            ack_deadline=_instant(data["ackDeadline"]),  # type: ignore[arg-type]
            status=data["status"],
            version_ids=list(data.get("versionIds") or []),
            chunk_ids=list(data.get("chunkIds") or []),
            replacement_version_id=data.get("replacementVersionId"),
            acked_at=_instant(data.get("ackedAt")),
            removed_count=data.get("removedCount"),
        )


@dataclass(frozen=True)
class RevocationPage:
    items: list[Revocation]
    next_cursor: str | None
