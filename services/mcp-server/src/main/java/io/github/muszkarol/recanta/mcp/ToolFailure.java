package io.github.muszkarol.recanta.mcp;

import org.jspecify.annotations.Nullable;

/** Reported to the agent as a tool error with the downstream reason code, e.g. {@code NO_GRANT}. */
public class ToolFailure extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String reason;

    public ToolFailure(String reason, String message) {
        this(reason, message, null);
    }

    public ToolFailure(String reason, String message, @Nullable Throwable cause) {
        super(reason + ": " + message, cause);
        this.reason = reason;
    }

    public String reason() {
        return reason;
    }
}
