package io.github.muszkarol.recanta.catalog.domain;

public class CatalogException extends RuntimeException {

    private final String code;

    public CatalogException(String code, String message) {
        super(message);
        this.code = code;
    }

    public String code() {
        return code;
    }

    public static CatalogException notFound(String what, String id) {
        return new CatalogException("NOT_FOUND", what + " not found: " + id);
    }

    public static CatalogException forbidden(String message) {
        return new CatalogException("FORBIDDEN", message);
    }

    public static CatalogException conflict(String message) {
        return new CatalogException("CONFLICT", message);
    }
}
