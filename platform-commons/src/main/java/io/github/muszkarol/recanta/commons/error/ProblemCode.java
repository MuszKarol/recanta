package io.github.muszkarol.recanta.commons.error;

/** A service's error code; its name is the {@code code} clients see in a problem response. */
public interface ProblemCode {

    String name();

    ErrorKind kind();
}
