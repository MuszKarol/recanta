package io.github.muszkarol.recanta.recall.application.port.out;

import java.util.Optional;

/** Email address of a person by subject id (Keycloak in the MVP). */
public interface RecipientDirectory {

    Optional<String> email(String tenantId, String subjectId);
}
