package com.recanta.catalog.application.port.in;

import com.recanta.catalog.domain.Document;
import com.recanta.catalog.domain.DocumentVersion;
import com.recanta.catalog.domain.VersionCleaning;
import com.recanta.catalog.domain.VersionScreening;
import java.util.List;

/** @param screenings the steward agent's findings and suggestions for those versions it screened */
public record DocumentDetails(Document document, String spaceName, List<DocumentVersion> versions,
        List<VersionScreening> screenings, List<VersionCleaning> cleanings) {}
