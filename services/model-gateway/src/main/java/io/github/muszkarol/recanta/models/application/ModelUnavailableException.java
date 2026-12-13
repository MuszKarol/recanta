package io.github.muszkarol.recanta.models.application;

/** The model server failed or answered with something the gateway could not use. */
public class ModelUnavailableException extends RuntimeException {

    public ModelUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }

    public ModelUnavailableException(String message) {
        super(message);
    }
}
