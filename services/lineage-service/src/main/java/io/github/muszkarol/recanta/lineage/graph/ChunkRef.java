package io.github.muszkarol.recanta.lineage.graph;

/** A chunk with the version, document and space it belongs to. */
public record ChunkRef(String spaceId, String documentId, String versionId, String chunkId) {}
