from __future__ import annotations


class RecantaError(Exception):
    """A failed call; ``status`` is the HTTP status and ``code`` the problem code, when Recanta sent one."""

    def __init__(self, message: str, status: int | None = None, code: str | None = None) -> None:
        super().__init__(message)
        self.status = status
        self.code = code
