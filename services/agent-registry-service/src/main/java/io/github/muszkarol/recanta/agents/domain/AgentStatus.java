package io.github.muszkarol.recanta.agents.domain;

/** ACTIVE agents may hold grants; SUSPENDED keep their history and can return; RETIRED is final. */
public enum AgentStatus {
    ACTIVE,
    SUSPENDED,
    RETIRED;

    public boolean canMoveTo(AgentStatus next) {
        return this != RETIRED && next != this;
    }
}
