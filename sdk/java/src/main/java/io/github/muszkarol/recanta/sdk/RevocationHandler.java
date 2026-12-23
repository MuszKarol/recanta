package io.github.muszkarol.recanta.sdk;

import io.github.muszkarol.recanta.sdk.model.Revocation;

/** Removes revoked chunks from the agent's caches, long-term memory and own indexes. */
@FunctionalInterface
public interface RevocationHandler {

    /** @return how many items were removed; reported with the acknowledgement */
    int remove(Revocation revocation) throws Exception;
}
