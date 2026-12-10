package io.github.muszkarol.recanta.recall.domain;

/** QUEUED: handed to notification-service, which reports SENT or FAILED. */
public enum NotificationStatus { DRAFT, QUEUED, SENT, READ, EXPORTED, FAILED }
