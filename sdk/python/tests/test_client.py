from __future__ import annotations

from datetime import datetime, timezone

import httpx
import pytest

from recanta import (
    Delivery,
    DeliveryChannel,
    RecantaClient,
    RecantaError,
    Recipient,
    sha256,
)

SEARCH = {
    "requestId": "req_1",
    "results": [
        {
            "content": "Refunds within 30 days.",
            "score": 0.03,
            "classification": 1,
            "extra": "ignored",
            "citation": {
                "documentId": "doc_1",
                "versionId": "ver_1",
                "chunkId": "chk_1",
                "spaceId": "spc_1",
                "title": "Refunds",
                "catalogUrl": "https://recanta.test/documents/doc_1",
            },
        }
    ],
}


def test_search_sends_token_model_and_query(server, client):
    server.on("POST", "/api/knowledge/search", body=SEARCH)

    response = client.search("refund period", spaces=["spc_1"], top_k=5)

    assert response.request_id == "req_1"
    assert response.results[0].citation.chunk_id == "chk_1"
    request = server.calls[0]
    assert str(request.url) == "https://recanta.test/api/knowledge/search"
    assert request.headers["Authorization"] == "Bearer agent-token"
    assert request.headers["Recanta-Model"] == "bielik-11b"
    assert server.bodies("POST", "/api/knowledge/search") == [
        {"query": "refund period", "spaces": ["spc_1"], "topK": 5}
    ]


def test_problem_responses_raise_with_code(server, client):
    server.on(
        "POST",
        "/api/knowledge/search",
        403,
        {"title": "Forbidden", "detail": "No active grant for space spc_9", "reason": "NO_GRANT"},
    )

    with pytest.raises(RecantaError) as raised:
        client.search("refunds")

    assert raised.value.status == 403
    assert raised.value.code == "NO_GRANT"
    assert str(raised.value) == "No active grant for space spc_9"


def test_retries_once_with_fresh_token_after_401(server):
    class Rotating:
        def __init__(self):
            self.current = "t0"

        def token(self):
            return self.current

        def invalidate(self):
            self.current = "t1"

    def spaces(request: httpx.Request) -> httpx.Response:
        if request.headers["Authorization"] == "Bearer t0":
            return httpx.Response(401)
        return httpx.Response(200, json=[{"spaceId": "spc_1", "maxClassification": 2}])

    server.on("GET", "/api/knowledge/spaces", responder=spaces)
    client = RecantaClient("https://recanta.test", Rotating(), http=server.http())

    assert [s.space_id for s in client.spaces()] == ["spc_1"]
    assert len(server.calls) == 2
    assert "Recanta-Model" not in server.calls[0].headers


def test_session_reports_hash_requests_and_citations(server, client):
    server.on("POST", "/api/knowledge/search", body=SEARCH).on(
        "POST",
        "/api/knowledge/answers",
        201,
        {"answerId": "ans_1", "receipt": "eyJ.x.y", "citationOutsideRetrieval": False},
    ).on("POST", "/api/knowledge/answers/ans_1/deliveries", responder=lambda _: httpx.Response(204))
    session = client.session()
    session.search("refund period")

    receipt = session.report("You can return goods within 30 days.", ["chk_1"], Recipient.user("anna"))
    client.add_delivery(
        receipt.answer_id,
        Delivery(
            DeliveryChannel.TICKET,
            "https://desk.test/T-1",
            "anna",
            datetime(2026, 12, 1, 10, 0, tzinfo=timezone.utc),
        ),
    )

    assert receipt.answer_id == "ans_1"
    assert server.bodies("POST", "/api/knowledge/answers") == [
        {
            "requestIds": ["req_1"],
            "answerHash": sha256("You can return goods within 30 days."),
            "citedChunkIds": ["chk_1"],
            "recipients": [{"subjectId": "anna", "type": "USER"}],
            "deliveries": [],
        }
    ]
    assert server.bodies("POST", "/api/knowledge/answers/ans_1/deliveries") == [
        {
            "channel": "TICKET",
            "target": "https://desk.test/T-1",
            "recipientId": "anna",
            "deliveredAt": "2026-12-01T10:00:00Z",
        }
    ]


def test_session_sends_content_only_when_asked(server, client):
    server.on("POST", "/api/knowledge/search", body=SEARCH).on(
        "POST",
        "/api/knowledge/answers",
        201,
        {"answerId": "ans_2", "receipt": "eyJ.x.y", "citationOutsideRetrieval": False, "contentStored": True},
    )
    session = client.session()
    session.search("refund period")

    receipt = session.report(
        "Within 30 days.",
        ["chk_1"],
        Recipient.user("anna"),
        question="How long can I return goods?",
        store_content=True,
    )

    assert receipt.content_stored
    body = server.bodies("POST", "/api/knowledge/answers")[0]
    assert body["question"] == "How long can I return goods?"
    assert body["answer"] == "Within 30 days."
    assert body["answerHash"] == sha256("Within 30 days.")


def test_session_refuses_citations_it_did_not_retrieve(server, client):
    server.on("POST", "/api/knowledge/search", body=SEARCH)
    session = client.session()

    with pytest.raises(RuntimeError):
        session.report("x", ["chk_1"], Recipient.user("anna"))
    session.search("refunds")
    with pytest.raises(ValueError, match="chk_9"):
        session.report("x", ["chk_9"], Recipient.user("anna"))
    assert server.bodies("POST", "/api/knowledge/answers") == []


def test_problem_fields_that_are_not_text_are_ignored(server, client):
    server.on("POST", "/api/knowledge/search", 400, {"detail": {"field": "query"}, "code": 7})

    with pytest.raises(RecantaError) as error:
        client.search("refund period")

    assert str(error.value) == "HTTP 400"
    assert error.value.code is None


def test_redirects_are_errors_and_not_followed(server, client):
    server.on(
        "POST",
        "/api/knowledge/search",
        responder=lambda _: httpx.Response(302, headers={"Location": "https://evil.test/"}),
    )

    with pytest.raises(RecantaError) as error:
        client.search("refund period")

    assert error.value.status == 302
    assert len(server.calls) == 1


@pytest.mark.parametrize("revocation_id", ["", ".", ".."])
def test_refuses_identifiers_that_are_dot_segments(server, client, revocation_id):
    with pytest.raises(ValueError):
        client.acknowledge(revocation_id, 1)

    assert not server.calls


def test_hash_is_lowercase_hex_sha256():
    assert sha256("abc") == "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"


def test_unreachable_server_raises_recanta_error():
    def refuse(request: httpx.Request) -> httpx.Response:
        raise httpx.ConnectError("refused", request=request)

    client = RecantaClient(
        "https://recanta.test", "t", http=httpx.Client(transport=httpx.MockTransport(refuse))
    )

    with pytest.raises(RecantaError, match="not reachable"):
        client.spaces()
