package io.github.muszkarol.recanta.steward.text;

import java.net.URI;
import java.util.Optional;

/** Where the pseudonymized text of each version lives: what agents were given, so what a diff must compare. */
public interface VersionTexts {

    void remember(String tenantId, String versionId, String documentId, URI text);

    Optional<URI> find(String tenantId, String versionId);
}
