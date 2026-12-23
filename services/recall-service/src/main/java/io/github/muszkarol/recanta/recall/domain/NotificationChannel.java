package io.github.muszkarol.recanta.recall.domain;

/**
 * EMAIL, SLACK and TEAMS are sent by the system; EXPORT goes on a list the process owner handles (external
 * recipients). A drafted notification is EMAIL; notification-service may deliver it through Slack or Teams.
 */
public enum NotificationChannel { EMAIL, SLACK, TEAMS, EXPORT }
