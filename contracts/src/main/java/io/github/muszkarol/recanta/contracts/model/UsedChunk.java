package io.github.muszkarol.recanta.contracts.model;

public record UsedChunk(
        String spaceId,
        String documentId,
        String versionId,
        String chunkId,
        int classification,
        int rank,
        float score) {}
