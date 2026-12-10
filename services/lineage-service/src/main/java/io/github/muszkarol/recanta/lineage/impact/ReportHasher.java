package io.github.muszkarol.recanta.lineage.impact;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/** SHA-256 over a canonical JSON form of the report: sorted properties and map keys, ISO-8601 instants. */
public class ReportHasher {

    private final JsonMapper canonical = JsonMapper.builder()
            .enable(MapperFeature.SORT_PROPERTIES_ALPHABETICALLY)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    public String hash(ImpactReport report) {
        ImpactReport unsigned = new ImpactReport(report.impactId(), report.tenantId(), report.scope(),
                report.targets(), report.summary(), report.exposures(), report.computedAt(), report.computedBy(), "");
        try {
            MessageDigest sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(canonical(unsigned).getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    String canonical(ImpactReport report) {
        return canonical.writeValueAsString(report);
    }

    public boolean verify(ImpactReport report) {
        return MessageDigest.isEqual(hash(report).getBytes(StandardCharsets.US_ASCII),
                report.hash().getBytes(StandardCharsets.US_ASCII));
    }
}
