package io.github.muszkarol.recanta.catalog.application.port.in;

import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import java.util.List;

public record DocumentDetails(Document document, List<DocumentVersion> versions) {}
