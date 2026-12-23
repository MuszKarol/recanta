package io.github.muszkarol.recanta.compliance.application;

import io.github.muszkarol.recanta.compliance.domain.ReportVersion;
import io.github.muszkarol.recanta.compliance.domain.TimelineEntry;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import tools.jackson.databind.json.JsonMapper;

/**
 * ZIP with the report version, the reach snapshot (with lineage's own check of its hash) and the full recall
 * timeline, including agent ACKs and read confirmations. The manifest lists the SHA-256 of every file.
 */
public class EvidencePackage {

    record Manifest(String reportId, int version, String versionHash, String impactId, String impactHash,
            boolean impactVerified, Map<String, String> files, Instant createdAt) {}

    record ImpactEvidence(CompliancePorts.ImpactSource.ImpactView impact, boolean verified) {}

    private final JsonMapper json;

    public EvidencePackage(JsonMapper json) {
        this.json = json;
    }

    public byte[] build(ReportVersion version, CompliancePorts.ImpactSource.ImpactView impact, boolean verified,
            List<TimelineEntry> timeline, Instant now) {
        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("report.json", json.writeValueAsBytes(version));
        files.put("impact.json", json.writeValueAsBytes(new ImpactEvidence(impact, verified)));
        files.put("timeline.json", json.writeValueAsBytes(timeline));
        Map<String, String> hashes = new LinkedHashMap<>();
        files.forEach((name, content) -> hashes.put(name, VersionHasher.sha256(content)));
        files.put("manifest.json", json.writeValueAsBytes(new Manifest(version.reportId(), version.version(),
                version.hash(), impact.impactId(), impact.hash(), verified, hashes, now)));
        var out = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(out)) {
            for (var file : files.entrySet()) {
                var entry = new ZipEntry(file.getKey());
                entry.setTime(now.toEpochMilli());
                zip.putNextEntry(entry);
                zip.write(file.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
