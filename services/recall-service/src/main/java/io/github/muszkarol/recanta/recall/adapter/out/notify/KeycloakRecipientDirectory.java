package io.github.muszkarol.recanta.recall.adapter.out.notify;

import io.github.muszkarol.recanta.recall.application.port.out.RecipientDirectory;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Looks people up in the Keycloak admin API; a missing user or email means the notification goes to export. */
public class KeycloakRecipientDirectory implements RecipientDirectory {

    record User(String id, String email, Boolean emailVerified) {}

    private final RestClient admin;
    private final String realm;

    public KeycloakRecipientDirectory(RestClient admin, String realm) {
        this.admin = admin;
        this.realm = realm;
    }

    @Override
    public Optional<String> email(String tenantId, String subjectId) {
        try {
            User user = admin.get().uri("/admin/realms/{realm}/users/{id}", realm, subjectId).retrieve()
                    .body(User.class);
            if (user == null || user.email() == null || user.email().isBlank()
                    || !Boolean.TRUE.equals(user.emailVerified())) {
                return Optional.empty();
            }
            return Optional.of(user.email());
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
