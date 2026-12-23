from __future__ import annotations

from collections.abc import Iterable, Sequence
from typing import Any
from urllib.parse import quote

import httpx

from ._version import __version__
from .errors import RecantaError
from .models import (
    AnswerReceipt,
    Delivery,
    Recipient,
    Revocation,
    RevocationPage,
    SearchResponse,
    SpaceAccess,
)
from .session import AnswerSession
from .tokens import StaticToken, TokenProvider

MODEL_HEADER = "Recanta-Model"


class RecantaClient:
    """Calls the Recanta gateway as an agent. Thread safe; close it, or use it as a context manager."""

    def __init__(
        self,
        base_url: str,
        tokens: TokenProvider | str,
        *,
        model: str | None = None,
        timeout: float = 10.0,
        http: httpx.Client | None = None,
    ) -> None:
        self._tokens: TokenProvider = StaticToken(tokens) if isinstance(tokens, str) else tokens
        headers = {"Accept": "application/json", "User-Agent": f"recanta-sdk-python/{__version__}"}
        if model:
            headers[MODEL_HEADER] = model
        self._http = http or httpx.Client(timeout=timeout)
        self._base_url = base_url.rstrip("/")
        self._headers = headers

    def __enter__(self) -> RecantaClient:
        return self

    def __exit__(self, *exc_info: object) -> None:
        self.close()

    def close(self) -> None:
        self._http.close()

    def search(self, query: str, spaces: Sequence[str] = (), top_k: int | None = None) -> SearchResponse:
        body: dict[str, Any] = {"query": query, "spaces": list(spaces)}
        if top_k is not None:
            body["topK"] = top_k
        return SearchResponse.from_json(self._call("POST", "/api/knowledge/search", body))

    def spaces(self) -> list[SpaceAccess]:
        return [
            SpaceAccess(s["spaceId"], int(s["maxClassification"]))
            for s in self._call("GET", "/api/knowledge/spaces")
        ]

    def report_answer(
        self,
        request_ids: Sequence[str],
        answer_hash: str,
        cited_chunk_ids: Iterable[str] = (),
        recipients: Iterable[Recipient] = (),
        deliveries: Iterable[Delivery] = (),
        question: str | None = None,
        answer: str | None = None,
    ) -> AnswerReceipt:
        """Reports an answer by its SHA-256; prefer :meth:`session`, which tracks the ids for you.

        ``question`` and ``answer`` are sent only for tenants that store answer content.
        """
        body: dict[str, Any] = {
            "requestIds": list(request_ids),
            "answerHash": answer_hash,
            "citedChunkIds": list(cited_chunk_ids),
            "recipients": [r.to_json() for r in recipients],
            "deliveries": [d.to_json() for d in deliveries],
        }
        if question is not None:
            body["question"] = question
        if answer is not None:
            body["answer"] = answer
        return AnswerReceipt.from_json(self._call("POST", "/api/knowledge/answers", body))

    def add_delivery(self, answer_id: str, delivery: Delivery) -> None:
        self._call("POST", f"/api/knowledge/answers/{_segment(answer_id)}/deliveries", delivery.to_json())

    def revocations(self, cursor: str | None = None) -> RevocationPage:
        params = {} if cursor is None else {"since": cursor}
        data = self._call("GET", "/api/knowledge/revocations", params=params)
        return RevocationPage(
            [Revocation.from_json(r) for r in data.get("items", [])], data.get("nextCursor")
        )

    def acknowledge(self, revocation_id: str, removed_count: int) -> Revocation:
        path = f"/api/knowledge/revocations/{_segment(revocation_id)}/ack"
        return Revocation.from_json(self._call("POST", path, {"removedCount": removed_count}))

    def session(self) -> AnswerSession:
        return AnswerSession(self)

    def _call(self, method: str, path: str, body: Any = None, params: dict[str, str] | None = None) -> Any:
        response = self._send(method, path, body, params)
        if response.status_code == 401:
            self._tokens.invalidate()
            response = self._send(method, path, body, params)
        if response.status_code >= 300:
            raise _problem(response)
        if response.status_code == 204 or not response.content:
            return None
        return response.json()

    def _send(self, method: str, path: str, body: Any, params: dict[str, str] | None) -> httpx.Response:
        headers = {**self._headers, "Authorization": f"Bearer {self._tokens.token()}"}
        try:
            return self._http.request(
                method, self._base_url + path, json=body, params=params, headers=headers
            )
        except httpx.HTTPError as e:
            raise RecantaError(f"Recanta not reachable at {self._base_url}") from e


def _segment(value: str) -> str:
    """Quotes an identifier for one path segment; dot segments would be collapsed into another path."""
    if value in ("", ".", ".."):
        raise ValueError(f"Invalid identifier: {value!r}")
    return quote(value, safe="")


def _problem(response: httpx.Response) -> RecantaError:
    detail, code = f"HTTP {response.status_code}", None
    try:
        data = response.json()
    except ValueError:
        data = None
    if isinstance(data, dict):
        detail = _text(data.get("detail")) or _text(data.get("title")) or detail
        code = _text(data.get("code")) or _text(data.get("reason"))
    return RecantaError(detail, response.status_code, code)


def _text(value: object) -> str | None:
    return value if isinstance(value, str) and value else None
