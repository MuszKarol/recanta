from __future__ import annotations

import json
from collections.abc import Callable
from dataclasses import dataclass, field

import httpx
import pytest

from recanta import RecantaClient

Responder = Callable[[httpx.Request], httpx.Response]


@dataclass
class FakeRecanta:
    """Routes by method and path (with query) to canned responses and records every request."""

    routes: dict[str, Responder] = field(default_factory=dict)
    calls: list[httpx.Request] = field(default_factory=list)

    def on(
        self,
        method: str,
        path: str,
        status: int = 200,
        body: object = None,
        responder: Responder | None = None,
    ) -> FakeRecanta:
        self.routes[f"{method} {path}"] = responder or (lambda _: httpx.Response(status, json=body))
        return self

    def handle(self, request: httpx.Request) -> httpx.Response:
        self.calls.append(request)
        target = request.url.raw_path.decode()
        route = self.routes.get(f"{request.method} {target}")
        return route(request) if route else httpx.Response(404, json={"title": "Not Found"})

    def bodies(self, method: str, path: str) -> list[dict]:
        return [
            json.loads(c.content)
            for c in self.calls
            if c.method == method and c.url.raw_path.decode() == path
        ]

    def http(self) -> httpx.Client:
        return httpx.Client(transport=httpx.MockTransport(self.handle))


@pytest.fixture
def server() -> FakeRecanta:
    return FakeRecanta()


@pytest.fixture
def client(server: FakeRecanta) -> RecantaClient:
    return RecantaClient("https://recanta.test/", "agent-token", model="bielik-11b", http=server.http())
