package io.github.muszkarol.recanta.extraction.extract;

import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Finds answer receipts (compact JWS issued by the answer ledger) in extracted text. The signature is not
 * checked here: an edge only widens the reach of a later recall, and lineage accepts it only for answers it
 * knows in the same tenant.
 */
public class ReceiptScanner {

    static final String RECEIPT_TYPE = "recanta-receipt+jws";
    // Starts only at a token boundary, so a long run of "eyJ" cannot make the scan quadratic.
    private static final Pattern COMPACT_JWS = Pattern.compile(
            "(?<![A-Za-z0-9_-])eyJ[A-Za-z0-9_-]{10,}+\\.eyJ[A-Za-z0-9_-]{10,}+\\.[A-Za-z0-9_-]{20,}+");
    private static final int MAX_RECEIPTS = 100;

    private final JsonMapper json;

    public ReceiptScanner(JsonMapper json) {
        this.json = json;
    }

    /** Answer ids of receipts issued for this tenant, in order of appearance. */
    public Set<String> answerIds(String text, String tenantId) {
        Set<String> found = new LinkedHashSet<>();
        Matcher m = COMPACT_JWS.matcher(text);
        while (m.find() && found.size() < MAX_RECEIPTS) {
            String[] parts = m.group().split("\\.");
            try {
                JsonNode header = decode(parts[0]);
                JsonNode claims = decode(parts[1]);
                if (RECEIPT_TYPE.equals(header.path("typ").asString(""))
                        && tenantId.equals(claims.path("tid").asString(""))
                        && claims.path("sub").asString("").startsWith("ans_")) {
                    found.add(claims.path("sub").asString());
                }
            } catch (IllegalArgumentException | JacksonException e) {
                // Looks like a token but is not one of ours.
            }
        }
        return found;
    }

    private JsonNode decode(String part) {
        return json.readTree(Base64.getUrlDecoder().decode(part));
    }
}
