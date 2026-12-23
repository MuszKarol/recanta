package io.github.muszkarol.recanta.sdk.model;

public record Recipient(String subjectId, RecipientType type) {

    public static Recipient user(String subjectId) {
        return new Recipient(subjectId, RecipientType.USER);
    }

    public static Recipient external(String address) {
        return new Recipient(address, RecipientType.EXTERNAL);
    }
}
