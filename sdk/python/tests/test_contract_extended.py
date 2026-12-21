"""Consumer side of the Knowledge API contract.

A fake server built from contracts/openapi/knowledge-api.yaml checks every request the SDK sends and answers
with a body that fills every property the contract declares. Optional properties may be absent or null.
"""

from __future__ import annotations

import json
import re
from datetime import datetime
from pathlib import Path
from typing import Any

import httpx
import pytest
import yaml

from recanta import Delivery, DeliveryChannel, RecantaClient, Recipient

pytestmark = pytest.mark.extended

SPEC_PATH = Path(__file__).resolve().parents[3] / "contracts" / "openapi" / "knowledge-api.yaml"
SPEC: dict[str, Any] = yaml.safe_load(SPEC_PATH.read_text())

TYPES = {
    "object": dict,
    "array": list,
    "string": str,
    "boolean": bool,
    "integer": int,
    "number": (int, float),
}


def resolve(schema: dict[str, Any]) -> dict[str, Any]:
    while "$ref" in schema:
        node: Any = SPEC
        for part in schema["$ref"].removeprefix("#/").split("/"):
            node = node[part]
        schema = node
    return schema


def violations(schema: dict[str, Any], value: Any, at: str) -> list[str]:
    schema = resolve(schema)
    kind = schema.get("type")
    if kind and (not isinstance(value, TYPES[kind]) or (kind in ("integer", "number") and value is True)):
        return [f"{at} should be {kind}, got {type(value).__name__}"]
    errors: list[str] = []
    if "enum" in schema and value not in schema["enum"]:
        errors.append(f"{at} = {value!r} is not one of {schema['enum']}")
    if isinstance(value, str):
        if "maxLength" in schema and len(value) > schema["maxLength"]:
            errors.append(f"{at} is longer than {schema['maxLength']}")
        if "pattern" in schema and not re.search(schema["pattern"], value):
            errors.append(f"{at} does not match {schema['pattern']}")
        if schema.get("format") == "date-time":
            try:
                datetime.fromisoformat(value.replace("Z", "+00:00"))
            except ValueError:
                errors.append(f"{at} = {value!r} is not a date-time")
    if isinstance(value, list):
        if len(value) < schema.get("minItems", 0):
            errors.append(f"{at} has fewer than {schema['minItems']} items")
        for i, item in enumerate(value):
            errors += violations(schema.get("items", {}), item, f"{at}[{i}]")
    if isinstance(value, dict):
        properties = schema.get("properties", {})
        missing = [name for name in schema.get("required", []) if value.get(name) is None]
        errors += [f"{at}.{name} is required" for name in missing]
        for name, item in value.items():
            if name in properties:
                if item is not None:
                    errors += violations(properties[name], item, f"{at}.{name}")
            elif isinstance(schema.get("additionalProperties"), dict):
                errors += violations(schema["additionalProperties"], item, f"{at}.{name}")
            else:
                errors.append(f"{at}.{name} is not in the contract")
    return errors


def example(schema: dict[str, Any]) -> Any:
    """A value that fills every declared property, so the SDK is tested against all of them."""
    schema = resolve(schema)
    if "enum" in schema:
        return schema["enum"][0]
    kind = schema.get("type")
    if kind == "object":
        if isinstance(schema.get("additionalProperties"), dict):
            return {"KEY": example(schema["additionalProperties"])}
        return {name: example(prop) for name, prop in schema.get("properties", {}).items()}
    if kind == "array":
        return [example(schema.get("items", {}))]
    if kind == "integer":
        return schema.get("minimum", 1)
    if kind == "number":
        return 0.5
    if kind == "boolean":
        return True
    if schema.get("format") == "date-time":
        return "2026-12-01T10:00:00Z"
    if schema.get("format") == "uri":
        return "https://recanta.test/resource"
    if schema.get("pattern") == "^[0-9a-f]{64}$":
        return "f" * 64
    return "s"


def operation(method: str, path: str) -> tuple[str, dict[str, Any]] | None:
    for template, item in SPEC["paths"].items():
        regex = "^" + re.sub(r"\\\{[^}]+\\\}", "[^/]+", re.escape(template)) + "$"
        if re.match(regex, path) and method.lower() in item:
            return template, item[method.lower()]
    return None


def json_schema(holder: dict[str, Any]) -> dict[str, Any] | None:
    for media, content in holder.get("content", {}).items():
        if media == "application/json" or media.endswith("+json"):
            return content.get("schema", {})
    return None


class ContractServer:
    def __init__(self) -> None:
        self.errors: list[str] = []
        self.operations: list[str] = []

    def handle(self, request: httpx.Request) -> httpx.Response:
        path = request.url.path
        found = operation(request.method, path)
        if found is None:
            self.errors.append(f"{request.method} {path} is not in the contract")
            return httpx.Response(404)
        template, op = found
        self.operations.append(op["operationId"])
        declared = {p["name"] for p in op.get("parameters", []) if p.get("in") == "query"}
        unknown = [name for name in request.url.params if name not in declared]
        self.errors += [f"query {name} is not in the contract" for name in unknown]
        body_schema = json_schema(op.get("requestBody", {}))
        if body_schema is not None:
            self.errors += violations(body_schema, json.loads(request.content), f"{template} request")
        elif request.content:
            self.errors.append(f"{template} takes no body")
        status, response = next((s, r) for s, r in op["responses"].items() if s.startswith("2"))
        schema = json_schema(resolve(response))
        if schema is None:
            return httpx.Response(int(status))
        return httpx.Response(int(status), json=example(schema))


@pytest.fixture
def contract() -> ContractServer:
    return ContractServer()


@pytest.fixture
def sdk(contract: ContractServer) -> RecantaClient:
    http = httpx.Client(transport=httpx.MockTransport(contract.handle))
    return RecantaClient("https://recanta.test", "agent-token", http=http)


def test_search_reads_every_declared_field(sdk: RecantaClient, contract: ContractServer) -> None:
    response = sdk.search("refund policy", spaces=["spc_1"], top_k=5)

    assert contract.errors == []
    assert response.request_id == "s"
    citation = response.results[0].citation
    assert (citation.document_id, citation.space_id) == ("s", "s")


def test_spaces(sdk: RecantaClient, contract: ContractServer) -> None:
    spaces = sdk.spaces()

    assert contract.errors == []
    assert spaces[0].space_id == "s"


def test_report_answer_with_content_and_deliveries(sdk: RecantaClient, contract: ContractServer) -> None:
    receipt = sdk.report_answer(
        ["req_1"],
        "f" * 64,
        cited_chunk_ids=["chk_1"],
        recipients=[Recipient.user("anna"), Recipient.external("ext@example.com")],
        deliveries=[Delivery(DeliveryChannel.EMAIL, "ticket-7", "anna")],
        question="How long for refunds?",
        answer="30 days.",
    )

    assert contract.errors == []
    assert receipt.answer_id == "s"
    assert receipt.content_stored is True


def test_session_reports_the_ids_it_collected(sdk: RecantaClient, contract: ContractServer) -> None:
    session = sdk.session()
    session.search("refund policy")
    session.report("30 days.", ["s"], Recipient.user("anna"), store_content=True, question="Refunds?")

    assert contract.errors == []
    assert contract.operations == ["search", "reportAnswer"]


def test_add_delivery(sdk: RecantaClient, contract: ContractServer) -> None:
    sdk.add_delivery("ans_1", Delivery(DeliveryChannel.SLACK, "#support", "anna", datetime(2026, 12, 1)))

    assert contract.errors == []


def test_revocations_and_acknowledgement(sdk: RecantaClient, contract: ContractServer) -> None:
    page = sdk.revocations(cursor="rev_0")
    revocation = page.items[0]
    acked = sdk.acknowledge(revocation.revocation_id, 2)

    assert contract.errors == []
    assert revocation.agent_id == "s"
    assert revocation.version_ids == ["s"]
    assert acked.removed_count == 0
    assert contract.operations == ["listRevocations", "ackRevocation"]


def test_the_contract_server_catches_drift(contract: ContractServer) -> None:
    http = httpx.Client(transport=httpx.MockTransport(contract.handle))
    http.post("https://recanta.test/api/knowledge/search", json={"q": "x", "topK": "5"})
    http.get("https://recanta.test/api/knowledge/everything")

    assert contract.errors == [
        "/api/knowledge/search request.query is required",
        "/api/knowledge/search request.q is not in the contract",
        "/api/knowledge/search request.topK should be integer, got str",
        "GET /api/knowledge/everything is not in the contract",
    ]
