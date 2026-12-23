package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.compliance.domain.Assessment;
import io.github.muszkarol.recanta.compliance.domain.Facts;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import org.jspecify.annotations.Nullable;
import tools.jackson.databind.json.JsonMapper;

/** SHA-256 over the JSON of a version's content, so an export can be traced to the exact version it shows. */
public class VersionHasher {

    private record Hashed(String reportId, int version, Facts facts, @Nullable Assessment assessment) {}

    private final JsonMapper json;

    public VersionHasher(JsonMapper json) {
        this.json = json;
    }

    public String hash(String reportId, int version, Facts facts, @Nullable Assessment assessment) {
        return sha256(json.writeValueAsBytes(new Hashed(reportId, version, facts, assessment)));
    }

    public static String sha256(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
