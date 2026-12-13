package io.github.muszkarol.recanta.retrieval.adapter.out.access;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServiceUnavailable;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.application.AccessScope.SpaceGrant;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort.DecisionUnavailableException;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessDecisionPort.RemoteDecision;
import io.github.muszkarol.recanta.retrieval.domain.Anonymization;
import io.github.muszkarol.recanta.retrieval.domain.ModelHosting;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AccessDecisionClientTest {

    private static final CallerContext CALLER = new CallerContext("acme", "anna", "support-bot", "support-bot",
            "customer-support", "sid", "jti", Set.of("knowledge:search"));

    private final RestClient.Builder builder = RestClient.builder().baseUrl("http://access");
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final AccessDecisionClient client = new AccessDecisionClient(builder.build());

    @Test
    void sendsTheCallerAndModelAndReadsTheAllowedSpaces() {
        server.expect(requestTo("http://access/internal/access/decide")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"caller": {"tenantId": "acme", "subjectId": "anna", "actorId": "support-bot",
                                    "purpose": "customer-support"},
                         "model": {"name": "bielik-11b", "hosting": "local"},
                         "requestedSpaceIds": ["spc_hr"]}"""))
                .andRespond(withSuccess("""
                        {"allowed": true, "spaces": [{"spaceId": "spc_hr", "maxLevel": 3, "grantId": "grt_1",
                          "anonymization": "PSEUDONYMIZED", "maxChunks": 8}]}""", MediaType.APPLICATION_JSON));

        RemoteDecision decision = client.decide(CALLER, new ModelUse("bielik-11b", ModelHosting.LOCAL),
                List.of("spc_hr"));

        assertThat(decision.spaces())
                .containsEntry("spc_hr", new SpaceGrant(3, "grt_1", Anonymization.PSEUDONYMIZED, 8));
        assertThat(decision.denialReason()).isNull();
    }

    @Test
    void simulatesWithTheReason() {
        server.expect(requestTo("http://access/internal/access/simulate")).andExpect(method(HttpMethod.POST))
                .andExpect(content().json("""
                        {"caller": {"tenantId": "acme", "subjectId": "anna", "actorId": "support-bot"},
                         "reason": "remediation rem_1", "requestedSpaceIds": []}"""))
                .andRespond(withSuccess("""
                        {"allowed": false, "denialReason": "NO_GRANT", "spaces": []}""", MediaType.APPLICATION_JSON));

        RemoteDecision decision = client.simulate(CALLER, new ModelUse("bielik-11b", ModelHosting.LOCAL),
                "remediation rem_1");

        assertThat(decision.spaces()).isEmpty();
        assertThat(decision.denialReason()).isEqualTo("NO_GRANT");
    }

    @Test
    void readsTheDenialReason() {
        server.expect(requestTo("http://access/internal/access/decide"))
                .andRespond(withSuccess("""
                        {"allowed": false, "denialReason": "MODEL_NOT_ALLOWED", "spaces": []}""",
                        MediaType.APPLICATION_JSON));

        RemoteDecision decision = client.decide(CALLER, new ModelUse("gpt-x", ModelHosting.EXTERNAL), List.of());

        assertThat(decision.spaces()).isEmpty();
        assertThat(decision.denialReason()).isEqualTo("MODEL_NOT_ALLOWED");
    }

    @Test
    void reportsAnErrorAsUnavailable() {
        server.expect(requestTo("http://access/internal/access/decide")).andRespond(withServiceUnavailable());

        assertThatThrownBy(() -> client.decide(CALLER, new ModelUse("gpt-x", ModelHosting.EXTERNAL), List.of()))
                .isInstanceOf(DecisionUnavailableException.class);
    }
}
