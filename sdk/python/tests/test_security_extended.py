from __future__ import annotations

import hashlib
import hmac
import json
import random

import httpx
import pytest

from recanta import RecantaClient, RecantaError, verify_webhook

pytestmark = [pytest.mark.extended]

SECRET = "whsec_test"
NOW = 1_765_000_100
TS = 1_765_000_000
BODY = json.dumps(
    {
        "event": "revocation.issued",
        "deliveryId": "whd_1",
        "revocation": {
            "tenantId": "acme",
            "revocationId": "rev_1",
            "recallId": "rcl_1",
            "agentId": "support-bot",
            "type": "ERROR",
            "severity": "HIGH",
            "documentId": "doc_1",
            "versionIds": ["ver_1"],
            "chunkIds": ["chk_1"],
            "replacementVersionId": None,
            "issuedAt": "2025-12-06T05:46:40Z",
            "ackDeadline": "2025-12-06T06:46:40Z",
        },
    },
    separators=(",", ":"),
)


def sign(body: str, timestamp: int | str = TS, secret: str = SECRET) -> str:
    return hmac.new(secret.encode(), f"{timestamp}.{body}".encode(), hashlib.sha256).hexdigest()


def header(body: str = BODY, timestamp: int = TS, secret: str = SECRET) -> str:
    return f"t={timestamp},v1={sign(body, timestamp, secret)}"


def refused(body: str | bytes, signature: str | None, secrets=SECRET, **kwargs) -> RecantaError:
    with pytest.raises(RecantaError) as caught:
        verify_webhook(body, signature, secrets, now=NOW, **kwargs)
    assert caught.value.code == "INVALID_SIGNATURE"
    assert caught.value.status == 401
    return caught.value


def test_a_correct_signature_verifies():
    assert verify_webhook(BODY, header(), SECRET, now=NOW).delivery_id == "whd_1"


@pytest.mark.parametrize(
    "signature",
    [
        None,
        "",
        ",",
        "t=",
        "v1=",
        "t=,v1=",
        f"v1={sign(BODY)}",
        f"t={TS}",
        f"t={TS},v1=",
        f"t={TS},v1={sign(BODY).upper()}",
        f"t={TS},v1={sign(BODY)[:-1]}",
        f"t={TS},v1={sign(BODY)}0",
        f"t={TS},v1= {sign(BODY)}x",
        f"t={TS},V1={sign(BODY)}",
        f"T={TS},v1={sign(BODY)}",
        f"t={TS},v0={sign(BODY)}",
        f"t={TS},v2={sign(BODY)}",
        f"t=-{TS},v1={sign(BODY)}",
        f"t=+{TS},v1={sign(BODY)}",
        f"t={TS}.0,v1={sign(BODY)}",
        f"t=0x{TS:x},v1={sign(BODY)}",
        f"t={TS + 1},v1={sign(BODY)}",
        f"t={TS - 1},v1={sign(BODY)}",
        f"t={TS},v1={hashlib.sha256(BODY.encode()).hexdigest()}",
        f"t={TS},v1={hmac.new(b'', f'{TS}.{BODY}'.encode(), hashlib.sha256).hexdigest()}",
        f"t={TS},v1={hmac.new(SECRET.encode(), BODY.encode(), hashlib.sha256).hexdigest()}",
        f"t={TS},v1={hmac.new(SECRET.encode(), f'{TS}.{BODY}'.encode(), hashlib.sha1).hexdigest()}",
        f"t={TS},v1={'0' * 64}",
        "t=" + "9" * 400 + f",v1={sign(BODY, '9' * 400)}",
        "t=" + "1" * 5000 + ",v1=00",
        f"t=\u0661\u0667\u0666\u0665,v1={sign(BODY)}",
        "t=" + "\u0661" * 400 + ",v1=00",
        f"t={TS},v1={sign(BODY)}".replace(",", ";"),
        "x" * 100_000,
        ",".join(["v1=00"] * 10_000),
    ],
)
def test_refuses_forged_or_malformed_signatures(signature):
    refused(BODY, signature)


@pytest.mark.parametrize(
    "body",
    [
        BODY.replace("chk_1", "chk_2"),
        BODY.replace("acme", "globex"),
        BODY + " ",
        " " + BODY,
        BODY + "\n",
        BODY.replace(",", ", ", 1),
        BODY.encode("utf-16").decode("latin-1"),
        BODY[:-1],
        "",
    ],
)
def test_refuses_a_body_changed_after_signing(body):
    refused(body, header())


@pytest.mark.parametrize(
    ("offset", "accepted"), [(0, True), (299, True), (300, True), (301, False), (-301, False)]
)
def test_enforces_the_replay_tolerance(offset, accepted):
    timestamp = NOW + offset
    if accepted:
        verify_webhook(BODY, header(timestamp=timestamp), SECRET, now=NOW)
    else:
        refused(BODY, header(timestamp=timestamp))


def test_refuses_signatures_from_other_secrets():
    # A trailing NUL is not listed: HMAC pads keys with zeros, so it signs like the plain key.
    for secret in ["whsec_tes", "whsec_test ", "WHSEC_TEST", "x", "whsec_test_2"]:
        refused(BODY, header(secret=secret))
    with pytest.raises(ValueError):
        verify_webhook(BODY, header(), [], now=NOW)


def test_random_tampering_is_always_refused():
    rng = random.Random(7)
    raw = bytearray(BODY.encode())
    valid = header()
    for _ in range(500):
        tampered = bytearray(raw)
        tampered[rng.randrange(len(tampered))] ^= 1 << rng.randrange(8)
        refused(bytes(tampered), valid)


def test_random_headers_never_raise_anything_but_a_refusal():
    rng = random.Random(11)
    alphabet = "tv1=,0123456789abcdef \u0661-+.x"
    for _ in range(2_000):
        noise = "".join(rng.choice(alphabet) for _ in range(rng.randrange(80)))
        refused(BODY, noise)


@pytest.fixture
def calls() -> list[httpx.Request]:
    return []


def client_for(calls: list[httpx.Request], responder) -> RecantaClient:
    def handle(request: httpx.Request) -> httpx.Response:
        calls.append(request)
        return responder(request)

    http = httpx.Client(transport=httpx.MockTransport(handle))
    return RecantaClient("https://recanta.test", "agent-token", http=http)


@pytest.mark.parametrize(
    "revocation_id",
    [
        "../../admin",
        "..",
        ".",
        "",
        "rev_1/../../x",
        "rev_1?ack=all",
        "rev_1#x",
        "rev 1",
        "rev%2F1",
        "\u0000",
        "/",
    ],
)
def test_keeps_identifiers_inside_their_path_segment(calls, revocation_id):
    revocation = {**json.loads(BODY)["revocation"], "status": "ACKNOWLEDGED"}
    client = client_for(calls, lambda _: httpx.Response(200, json=revocation))

    try:
        client.acknowledge(revocation_id, 1)
    except ValueError:
        assert not calls
        return
    parts = calls[0].url.raw_path.decode().split("/")
    assert parts[:4] == ["", "api", "knowledge", "revocations"]
    assert parts[5:] == ["ack"]
    assert parts[4] not in ("", ".", "..")
    assert not any(c in parts[4] for c in "?# ")


@pytest.mark.parametrize("status", [301, 302, 303, 307, 308])
def test_never_follows_redirects_with_the_token(calls, status):
    client = client_for(
        calls, lambda _: httpx.Response(status, headers={"Location": "https://evil.test/steal"})
    )

    with pytest.raises(RecantaError):
        client.search("x")
    assert all(call.url.host == "recanta.test" for call in calls)


def test_retries_a_refused_token_only_once(calls):
    client = client_for(calls, lambda _: httpx.Response(401, json={"title": "Unauthorized"}))

    with pytest.raises(RecantaError) as caught:
        client.search("x")
    assert caught.value.status == 401
    assert len(calls) == 2


@pytest.mark.parametrize(
    "body",
    [
        {"detail": 42},
        {"detail": {"nested": True}},
        {"detail": ["a"]},
        {"code": 7},
        {"title": None},
        ["detail"],
        "detail",
        None,
    ],
)
def test_problem_responses_always_yield_text(calls, body):
    client = client_for(calls, lambda _: httpx.Response(400, json=body))

    with pytest.raises(RecantaError) as caught:
        client.search("x")
    assert isinstance(str(caught.value), str)
    assert isinstance(caught.value.args[0], str)
    assert caught.value.code is None or isinstance(caught.value.code, str)


@pytest.mark.parametrize("content", [b"<html>", b"\xff\xfe", b"{", b"x" * 1_000_000])
def test_non_json_errors_still_raise_recanta_errors(calls, content):
    client = client_for(calls, lambda _: httpx.Response(500, content=content))

    with pytest.raises(RecantaError) as caught:
        client.search("x")
    assert caught.value.status == 500


def test_the_token_is_not_part_of_error_messages(calls):
    client = client_for(calls, lambda _: httpx.Response(500, json={"title": "boom"}))

    with pytest.raises(RecantaError) as caught:
        client.search("x")
    assert "agent-token" not in str(caught.value)
    assert "agent-token" not in repr(caught.value)
