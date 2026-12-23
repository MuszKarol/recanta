package com.recanta.retrieval.application.port.out;

public class UsageNotRecordedException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public UsageNotRecordedException(String message, Throwable cause) {
        super(message, cause);
    }
}
