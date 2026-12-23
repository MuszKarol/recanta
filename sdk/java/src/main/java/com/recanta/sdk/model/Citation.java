package com.recanta.sdk.model;

public record Citation(String documentId, String versionId, String chunkId, String spaceId, String title,
        String catalogUrl) {}
