package io.github.muszkarol.recanta.recall.application.port.in;

/** A human decision sent to the workflow: who decided and why. */
public record Decision(String actorId, String reason) {}
