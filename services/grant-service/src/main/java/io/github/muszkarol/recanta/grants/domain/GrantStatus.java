package io.github.muszkarol.recanta.grants.domain;

/** SUSPENDED keeps the OpenFGA relation so reinstating needs no new approval; REVOKED and EXPIRED are final. */
public enum GrantStatus {
    PENDING,
    ACTIVE,
    SUSPENDED,
    REVOKED,
    EXPIRED;

    public boolean isFinal() {
        return this == REVOKED || this == EXPIRED;
    }
}
