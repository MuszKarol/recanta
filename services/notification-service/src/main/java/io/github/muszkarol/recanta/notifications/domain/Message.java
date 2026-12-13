package io.github.muszkarol.recanta.notifications.domain;

/** A rendered notification; every channel formats the same subject and body. */
public record Message(String subject, String body, String readLink) {}
