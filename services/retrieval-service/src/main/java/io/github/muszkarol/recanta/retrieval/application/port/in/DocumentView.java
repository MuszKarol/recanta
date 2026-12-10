package io.github.muszkarol.recanta.retrieval.application.port.in;

public record DocumentView(String documentId, String versionId, String spaceId, String title, String content,
        int classification, String catalogUrl, String requestId) {}
