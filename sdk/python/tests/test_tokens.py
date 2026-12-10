from __future__ import annotations

from urllib.parse import parse_qs

import httpx
import pytest

from recanta import ClientCredentials, RecantaError


class Clock:
    def __init__(self):
        self.now = 1000.0

    def __call__(self):
        return self.now


def test_caches_until_shortly_before_expiry():
    issued = []

    def token(request: httpx.Request) -> httpx.Response:
        issued.append(parse_qs(request.content.decode()))
        return httpx.Response(200, json={"access_token": f"tok{len(issued)}", "expires_in": 300})

    clock = Clock()
    tokens = ClientCredentials.keycloak(
        "https://id.test/realms/recanta/",
        "support-bot",
        "s3cret",
        "knowledge:search",
        http=httpx.Client(transport=httpx.MockTransport(token)),
        clock=clock,
    )

    assert tokens.token() == "tok1"
    clock.now += 200
    assert tokens.token() == "tok1"
    clock.now += 80
    assert tokens.token() == "tok2"
    tokens.invalidate()
    assert tokens.token() == "tok3"
    assert issued[0] == {
        "grant_type": ["client_credentials"],
        "client_id": ["support-bot"],
        "client_secret": ["s3cret"],
        "scope": ["knowledge:search"],
    }


def test_rejected_client_raises():
    http = httpx.Client(
        transport=httpx.MockTransport(lambda _: httpx.Response(401, json={"error": "invalid_client"}))
    )
    tokens = ClientCredentials("https://id.test/token", "bot", "wrong", http=http)

    with pytest.raises(RecantaError) as raised:
        tokens.token()
    assert raised.value.status == 401
