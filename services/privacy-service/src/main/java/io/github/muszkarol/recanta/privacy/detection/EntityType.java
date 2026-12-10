package io.github.muszkarol.recanta.privacy.detection;

/**
 * @param identifiesPerson whether a distinct value counts as a separate data subject in GDPR reach
 */
public enum EntityType {
    PESEL(true),
    NIP(false),
    REGON(false),
    IBAN(false),
    ID_CARD(true),
    EMAIL(true),
    PHONE(true),
    PERSON(true),
    LOCATION(false);

    private final boolean identifiesPerson;

    EntityType(boolean identifiesPerson) {
        this.identifiesPerson = identifiesPerson;
    }

    public boolean identifiesPerson() {
        return identifiesPerson;
    }
}
