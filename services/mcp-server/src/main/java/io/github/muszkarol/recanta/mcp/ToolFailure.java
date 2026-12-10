package io.github.muszkarol.recanta.mcp;

/** Reported to the agent as a tool error with the downstream reason code, e.g. {@code NO_GRANT}. */
public class ToolFailure extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String reason;

    public ToolFailure(String reason, String message) {
        super(reason + ": " + message);
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}
