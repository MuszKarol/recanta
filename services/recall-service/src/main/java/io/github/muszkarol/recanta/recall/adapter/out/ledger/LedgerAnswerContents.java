package io.github.muszkarol.recanta.recall.adapter.out.ledger;

import io.github.muszkarol.recanta.recall.application.port.out.AnswerContents;
import java.util.Optional;
import java.util.function.Function;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.client.web.client.RequestAttributeClientRegistrationIdResolver;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** {@code GET /api/knowledge/answers/{id}/content} with a client credentials token of the tenant. */
public class LedgerAnswerContents implements AnswerContents {

    private final RestClient http;
    private final Function<String, String> registrationForTenant;

    public LedgerAnswerContents(RestClient http, Function<String, String> registrationForTenant) {
        this.http = http;
        this.registrationForTenant = registrationForTenant;
    }

    @Override
    public Optional<Stored> content(String tenantId, String answerId, String purpose) {
        try {
            return Optional.ofNullable(http.get()
                    .uri(b -> b.path("/api/knowledge/answers/{id}/content").queryParam("purpose", purpose)
                            .build(answerId))
                    .attributes(RequestAttributeClientRegistrationIdResolver.clientRegistrationId(
                            registrationForTenant.apply(tenantId)))
                    .retrieve().body(Stored.class));
        } catch (HttpClientErrorException e) {
            if (e.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                return Optional.empty();
            }
            throw e;
        }
    }
}
