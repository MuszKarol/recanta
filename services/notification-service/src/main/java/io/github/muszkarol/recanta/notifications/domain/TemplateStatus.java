package io.github.muszkarol.recanta.notifications.domain;

/** DRAFT until a second person approves it; approving retires the previously approved version. */
public enum TemplateStatus { DRAFT, APPROVED, RETIRED }
