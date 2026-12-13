from __future__ import annotations

import threading

import httpx

from recanta import FileCursorStore, MemoryCursorStore, RevocationPoller


def revocation(rid: str, status: str) -> dict:
    return {
        "revocationId": rid,
        "recallId": "rcl_1",
        "agentId": "support-bot",
        "type": "LEAK",
        "severity": "CRITICAL",
        "documentId": "doc_1",
        "versionIds": ["ver_1"],
        "chunkIds": ["chk_1", "chk_2"],
        "replacementVersionId": None,
        "issuedAt": "2026-12-01T09:10:00Z",
        "ackDeadline": "2026-12-01T13:10:00Z",
        "status": status,
        "ackedAt": None,
        "removedCount": None,
    }


def test_handles_acknowledges_and_advances_cursor(server, client):
    server.on(
        "GET",
        "/api/knowledge/revocations",
        body={"items": [revocation("rev_1", "ACKED"), revocation("rev_2", "ISSUED")], "nextCursor": "rev_2"},
    ).on("GET", "/api/knowledge/revocations?since=rev_2", body={"items": [], "nextCursor": "rev_2"}).on(
        "POST", "/api/knowledge/revocations/rev_2/ack", body=revocation("rev_2", "ACKED")
    )
    removed: list[str] = []
    cursors = MemoryCursorStore()

    def handler(r):
        removed.extend(r.chunk_ids)
        return len(r.chunk_ids)

    assert RevocationPoller(client, handler, cursors).poll_once() == 1

    assert removed == ["chk_1", "chk_2"]
    assert server.bodies("POST", "/api/knowledge/revocations/rev_2/ack") == [{"removedCount": 2}]
    assert cursors.load() == "rev_2"


def test_keeps_cursor_when_removal_fails(server, client):
    server.on(
        "GET",
        "/api/knowledge/revocations?since=rev_0",
        body={"items": [revocation("rev_1", "ISSUED")], "nextCursor": "rev_1"},
    )

    def failing(_):
        raise OSError("vector store down")

    cursors = MemoryCursorStore("rev_0")
    assert RevocationPoller(client, failing, cursors).poll_once() == 0

    assert cursors.load() == "rev_0"
    assert server.bodies("POST", "/api/knowledge/revocations/rev_1/ack") == []


def test_background_polling_stops_cleanly(server, client):
    polled = threading.Event()

    def feed(_: httpx.Request) -> httpx.Response:
        polled.set()
        return httpx.Response(200, json={"items": [], "nextCursor": None})

    server.on("GET", "/api/knowledge/revocations", responder=feed)
    poller = RevocationPoller(client, lambda r: 0, interval=60)

    poller.start()
    assert polled.wait(5)
    poller.stop()


def test_file_cursor_survives_restarts(tmp_path):
    path = tmp_path / "state" / "revocations.cursor"
    FileCursorStore(path).save("rev_7")

    assert FileCursorStore(path).load() == "rev_7"
    assert path.read_text() == "rev_7"
    assert FileCursorStore(tmp_path / "missing").load() is None
