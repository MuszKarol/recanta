from __future__ import annotations

import threading
import time
from collections.abc import Callable
from typing import Protocol

import httpx

from .errors import RecantaError

_EARLY_REFRESH_SECONDS = 30


class TokenProvider(Protocol):
    def token(self) -> str: ...

    def invalidate(self) -> None: ...


class StaticToken:
    def __init__(self, value: str) -> None:
        self._value = value

    def token(self) -> str:
        return self._value

    def invalidate(self) -> None:
        pass


class ClientCredentials:
    """OAuth2 client credentials grant with a cached token, refreshed shortly before it expires."""

    def __init__(
        self,
        token_url: str,
        client_id: str,
        client_secret: str,
        scope: str | None = None,
        http: httpx.Client | None = None,
        clock: Callable[[], float] = time.monotonic,
    ) -> None:
        self._token_url = token_url
        self._form = {
            "grant_type": "client_credentials",
            "client_id": client_id,
            "client_secret": client_secret,
        }
        if scope:
            self._form["scope"] = scope
        self._http = http or httpx.Client(timeout=10.0)
        self._clock = clock
        self._lock = threading.Lock()
        self._value: str | None = None
        self._expires_at = 0.0

    @classmethod
    def keycloak(
        cls, realm_url: str, client_id: str, client_secret: str, scope: str | None = None, **kwargs
    ) -> ClientCredentials:
        """``realm_url`` such as ``https://id.example.com/realms/recanta``."""
        return cls(
            realm_url.rstrip("/") + "/protocol/openid-connect/token",
            client_id,
            client_secret,
            scope,
            **kwargs,
        )

    def token(self) -> str:
        with self._lock:
            if self._value is None or self._clock() >= self._expires_at:
                self._fetch()
            assert self._value is not None
            return self._value

    def invalidate(self) -> None:
        with self._lock:
            self._value = None

    def _fetch(self) -> None:
        try:
            response = self._http.post(self._token_url, data=self._form)
        except httpx.HTTPError as e:
            raise RecantaError(f"Token endpoint not reachable at {self._token_url}") from e
        if response.status_code != 200:
            raise RecantaError(f"Token request failed with HTTP {response.status_code}", response.status_code)
        body = response.json()
        self._value = body["access_token"]
        lifetime = float(body.get("expires_in", 60))
        self._expires_at = self._clock() + max(lifetime - _EARLY_REFRESH_SECONDS, 0)
