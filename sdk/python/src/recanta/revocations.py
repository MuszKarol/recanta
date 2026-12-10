from __future__ import annotations

import logging
import os
import tempfile
import threading
from collections.abc import Callable
from pathlib import Path
from typing import TYPE_CHECKING, Protocol

from .models import Revocation

if TYPE_CHECKING:
    from .client import RecantaClient

log = logging.getLogger(__name__)

RevocationHandler = Callable[[Revocation], int]
"""Removes the revoked chunks from caches, memory and own indexes; returns how many were removed."""


class CursorStore(Protocol):
    def load(self) -> str | None: ...

    def save(self, cursor: str) -> None: ...


class MemoryCursorStore:
    def __init__(self, cursor: str | None = None) -> None:
        self._cursor = cursor

    def load(self) -> str | None:
        return self._cursor

    def save(self, cursor: str) -> None:
        self._cursor = cursor


class FileCursorStore:
    """Keeps the cursor in a file, replaced atomically, so a restart does not handle revocations twice."""

    def __init__(self, path: str | os.PathLike[str]) -> None:
        self._path = Path(path)

    def load(self) -> str | None:
        try:
            value = self._path.read_text(encoding="utf-8").strip()
        except FileNotFoundError:
            return None
        return value or None

    def save(self, cursor: str) -> None:
        self._path.parent.mkdir(parents=True, exist_ok=True)
        fd, tmp = tempfile.mkstemp(dir=self._path.parent, prefix=self._path.name, suffix=".tmp")
        with os.fdopen(fd, "w", encoding="utf-8") as f:
            f.write(cursor)
        os.replace(tmp, self._path)


class RevocationPoller:
    """Reads the revocation feed, hands each revocation to the handler and acknowledges it.

    The cursor moves only past revocations that were handled, so a failing handler sees them again.
    """

    def __init__(
        self,
        client: RecantaClient,
        handler: RevocationHandler,
        cursors: CursorStore | None = None,
        interval: float = 60.0,
    ) -> None:
        self._client = client
        self._handler = handler
        self._cursors = cursors or MemoryCursorStore()
        self._interval = interval
        self._lock = threading.Lock()
        self._stop = threading.Event()
        self._thread: threading.Thread | None = None

    def poll_once(self) -> int:
        """Handles everything pending and returns the number of acknowledged revocations."""
        acknowledged = 0
        with self._lock:
            cursor = self._cursors.load()
            while True:
                page = self._client.revocations(cursor)
                if not page.items:
                    return acknowledged
                for revocation in page.items:
                    if not revocation.acknowledged:
                        try:
                            removed = self._handler(revocation)
                        except Exception:
                            log.warning(
                                "Removing revocation %s failed", revocation.revocation_id, exc_info=True
                            )
                            return acknowledged
                        self._client.acknowledge(revocation.revocation_id, removed)
                        acknowledged += 1
                    cursor = revocation.revocation_id
                    self._cursors.save(cursor)

    def start(self) -> None:
        """Polls on a daemon thread until :meth:`stop`."""
        if self._thread is not None:
            return
        self._stop.clear()
        self._thread = threading.Thread(target=self._run, name="recanta-revocations", daemon=True)
        self._thread.start()

    def stop(self) -> None:
        self._stop.set()
        if self._thread is not None:
            self._thread.join()
            self._thread = None

    def _run(self) -> None:
        while not self._stop.is_set():
            try:
                self.poll_once()
            except Exception:
                log.warning("Polling revocations failed", exc_info=True)
            self._stop.wait(self._interval)
