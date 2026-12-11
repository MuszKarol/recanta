package io.github.muszkarol.recanta.ledger.receipt;

import java.util.List;

/**
 * Receipt payload. Short claim names keep receipts small enough for a ticket footer.
 *
 * @param sub answer id
 * @param ahs SHA-256 of the answer text, computed by the agent
 * @param cit cited chunk ids
 * @param iat issue time, epoch seconds
 */
public record ReceiptClaims(String iss, String sub, String tid, String agt, String ahs, List<String> cit, long iat) {

    public ReceiptClaims {
        cit = List.copyOf(cit);
    }
}
