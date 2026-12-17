import pytest

from recanta import RecantaError, verify_webhook

SECRET = "whsec_test"
BODY = (
    '{"event":"revocation.issued","deliveryId":"whd_1","revocation":{'
    '"tenantId":"acme","revocationId":"rev_1","recallId":"rcl_1","agentId":"support-bot",'
    '"type":"ERROR","severity":"HIGH","documentId":"doc_1","versionIds":["ver_1"],'
    '"chunkIds":["chk_1","chk_2"],"replacementVersionId":null,'
    '"issuedAt":"2025-12-06T05:46:40Z","ackDeadline":"2025-12-06T06:46:40Z"}}'
)
# Same vector as the Java SDK and the server's signature test.
V1 = "44348779db65ea008289665dc6c1a9b1b90c4f8c8e7619929be8a5c4a12e5756"
NOW = 1_765_000_100


def test_verifies_and_parses_the_revocation():
    event = verify_webhook(BODY.encode(), f"t=1765000000,v1={V1}", SECRET, now=NOW)

    assert event.delivery_id == "whd_1"
    assert event.revocation.chunk_ids == ["chk_1", "chk_2"]
    assert event.revocation.status == "ISSUED"


def test_accepts_any_matching_secret_during_rotation():
    event = verify_webhook(BODY, f"t=1765000000,v1=00ff,v1={V1}", ["whsec_new", SECRET], now=NOW)

    assert event.event == "revocation.issued"


@pytest.mark.parametrize(
    ("body", "header", "secret", "tolerance"),
    [
        (BODY.replace("chk_2", "chk_3"), f"t=1765000000,v1={V1}", SECRET, 300),
        (BODY, f"t=1765000000,v1={V1}", "whsec_other", 300),
        (BODY, f"t=1765000000,v1={V1}", SECRET, 30),
        (BODY, f"v1={V1}", SECRET, 300),
        (BODY, "t=x,v1=zz", SECRET, 300),
        (BODY, None, SECRET, 300),
        (BODY, "t=" + "9" * 5000 + f",v1={V1}", SECRET, 300),
    ],
)
def test_rejects_tampering_wrong_secrets_and_replays(body, header, secret, tolerance):
    with pytest.raises(RecantaError) as error:
        verify_webhook(body, header, secret, tolerance=tolerance, now=NOW)

    assert error.value.code == "INVALID_SIGNATURE"
