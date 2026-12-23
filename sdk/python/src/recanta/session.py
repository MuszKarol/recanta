from __future__ import annotations

import hashlib
import threading
from collections.abc import Iterable, Sequence
from typing import TYPE_CHECKING

from .models import AnswerReceipt, Delivery, Recipient, SearchResponse

if TYPE_CHECKING:
    from .client import RecantaClient

MAX_REQUESTS = 50


def sha256(text: str) -> str:
    return hashlib.sha256(text.encode("utf-8")).hexdigest()


class AnswerSession:
    """Tracks the retrievals behind one answer and reports it, so a later recall reaches its recipients."""

    def __init__(self, client: RecantaClient) -> None:
        self._client = client
        self._lock = threading.Lock()
        self._request_ids: list[str] = []
        self._retrieved: set[str] = set()

    @property
    def request_ids(self) -> list[str]:
        with self._lock:
            return list(self._request_ids)

    def search(self, query: str, spaces: Sequence[str] = (), top_k: int | None = None) -> SearchResponse:
        with self._lock:
            if len(self._request_ids) >= MAX_REQUESTS:
                raise RuntimeError(f"One answer can draw on at most {MAX_REQUESTS} retrievals")
        response = self._client.search(query, spaces, top_k)
        with self._lock:
            self._request_ids.append(response.request_id)
            self._retrieved.update(r.citation.chunk_id for r in response.results)
        return response

    def report(
        self,
        answer: str,
        cited_chunk_ids: Iterable[str],
        recipients: Recipient | Iterable[Recipient],
        deliveries: Iterable[Delivery] = (),
        question: str | None = None,
        store_content: bool = False,
    ) -> AnswerReceipt:
        """Reports the answer; citations must come from this session.

        Only its SHA-256 leaves the agent unless ``store_content`` is set, for tenants that store the question
        and answer so a recall can correct the answer later.
        """
        cited = list(cited_chunk_ids)
        with self._lock:
            if not self._request_ids:
                raise RuntimeError("Nothing was retrieved in this session")
            unknown = [c for c in cited if c not in self._retrieved]
            request_ids = list(self._request_ids)
        if unknown:
            raise ValueError(f"Cited chunks were not retrieved in this session: {unknown}")
        targets = [recipients] if isinstance(recipients, Recipient) else list(recipients)
        if store_content:
            return self._client.report_answer(
                request_ids, sha256(answer), cited, targets, deliveries, question=question, answer=answer
            )
        return self._client.report_answer(request_ids, sha256(answer), cited, targets, deliveries)
