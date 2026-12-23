package io.github.muszkarol.recanta.contracts.model;

/**
 * INITIAL is the first message about a recall; REMINDER follows when the recipient has not confirmed reading;
 * CORRECTION carries corrected answers approved after the first message went out.
 */
public enum NotificationKind { INITIAL, REMINDER, CORRECTION }
