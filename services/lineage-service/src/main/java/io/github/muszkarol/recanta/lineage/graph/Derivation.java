package io.github.muszkarol.recanta.lineage.graph;

import java.time.Instant;

/** An answer that came back as a document version. */
public record Derivation(String answerId, String spaceId, String documentId, String versionId, Instant detectedAt) {}
