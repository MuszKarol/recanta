package io.github.muszkarol.recanta.agents.domain;

public class AgentException extends RuntimeException {

    public enum Code { FORBIDDEN, NOT_FOUND, CONFLICT, INVALID }

    private final Code code;

    public AgentException(Code code, String message) {
        super(message);
        this.code = code;
    }

    public Code code() {
        return code;
    }

    public static AgentException notFound(String agentId) {
        return new AgentException(Code.NOT_FOUND, "Agent " + agentId + " not found");
    }
}
