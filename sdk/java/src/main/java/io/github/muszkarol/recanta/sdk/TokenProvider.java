package io.github.muszkarol.recanta.sdk;

/**
 * Supplies the access token for each call. Agents acting for a user pass a token obtained by token exchange;
 * agents acting on their own can use {@link ClientCredentials}.
 */
@FunctionalInterface
public interface TokenProvider {

    String token();

    /** Called after a 401, so a cached token is fetched again once. */
    default void invalidate() {}

    static TokenProvider of(String token) {
        return () -> token;
    }
}
