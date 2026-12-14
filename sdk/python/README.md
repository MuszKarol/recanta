# recanta (Python)

Client for agents that use Recanta: knowledge search, answer reporting and the revocation feed. Python 3.10+, depends only on httpx.

## Install and test

```bash
pip install -e '.[dev]'
pytest
ruff check . && ruff format --check .
```

## Usage

```python
import os
from recanta import ClientCredentials, RecantaClient, Recipient

tokens = ClientCredentials.keycloak(
    "https://id.example.com/realms/recanta", "support-bot", os.environ["RECANTA_CLIENT_SECRET"]
)
with RecantaClient("https://recanta.example.com", tokens, model="bielik-11b") as recanta:
    # One session per answer: it remembers request ids and retrieved chunks.
    session = recanta.session()
    found = session.search("refund period for online orders")
    answer, cited = llm_answer(found.results)
    receipt = session.report(answer, cited, Recipient.user("anna"))
```

Only the SHA-256 of the answer leaves the process. Citing a chunk the session did not retrieve raises `ValueError`.

Revocations: the handler drops the chunks from caches and indexes and returns the number removed. The poller acknowledges each revocation and moves the cursor only after the handler succeeds.

```python
from recanta import FileCursorStore, RevocationPoller

poller = RevocationPoller(
    recanta, lambda r: cache.remove_all(r.chunk_ids), FileCursorStore("state/revocations.cursor"), interval=60
)
poller.start()
```

Webhooks: an agent with a webhook URL gets each revocation pushed to it, signed with its webhook secret. Verify the raw body before parsing it, answer 2xx, then handle and acknowledge as above. Retries reuse `delivery_id`. Pass the old and new secret while rotating.

```python
from recanta import SIGNATURE_HEADER, verify_webhook

event = verify_webhook(
    request.body, request.headers.get(SIGNATURE_HEADER), os.environ["RECANTA_WEBHOOK_SECRET"]
)
removed = cache.remove_all(event.revocation.chunk_ids)
recanta.acknowledge(event.revocation.revocation_id, removed)
```

Failed calls raise `RecantaError` with `status` and the problem `code`. A 401 is retried once with a fresh token.
