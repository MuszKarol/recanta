package io.github.muszkarol.recanta.privacy.pseudonym;

import io.github.muszkarol.recanta.privacy.detection.EntityType;
import java.util.List;
import java.util.Optional;

/** Token to encrypted value mapping, kept apart from documents and findings. */
public interface PseudonymStore {

    record Pseudonym(String token, String tenantId, EntityType type, String ciphertext) {}

    void saveIfAbsent(Pseudonym pseudonym);

    Optional<Pseudonym> find(String tenantId, String token);

    List<String> versionsContaining(String tenantId, String token);
}
