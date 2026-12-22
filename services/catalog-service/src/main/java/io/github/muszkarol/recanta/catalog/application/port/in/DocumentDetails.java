package io.github.muszkarol.recanta.catalog.application.port.in;

import io.github.muszkarol.recanta.catalog.domain.Document;
import io.github.muszkarol.recanta.catalog.domain.DocumentVersion;
import io.github.muszkarol.recanta.catalog.domain.VersionCleaning;
import io.github.muszkarol.recanta.catalog.domain.VersionScreening;
import java.util.List;

/** @param screenings the steward agent's findings and suggestions for those versions it screened */
public record DocumentDetails(Document document, String spaceName, List<DocumentVersion> versions,
        List<VersionScreening> screenings, List<VersionCleaning> cleanings) {}
