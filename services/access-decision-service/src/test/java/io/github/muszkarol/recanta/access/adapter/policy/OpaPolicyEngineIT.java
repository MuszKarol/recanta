package io.github.muszkarol.recanta.access.adapter.policy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.access.application.port.PolicyEngine.PolicyUnavailableException;
import io.github.muszkarol.recanta.access.domain.DenialReason;
import io.github.muszkarol.recanta.access.domain.GrantView;
import io.github.muszkarol.recanta.access.domain.ModelUse;
import io.github.muszkarol.recanta.access.domain.PolicyVerdict;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.MountableFile;

/** Runs the repository's Rego bundle in a real OPA server. */
@Tag("integration")
@Testcontainers(disabledWithoutDocker = true)
class OpaPolicyEngineIT {

    static final Instant NOW = Instant.parse("2026-12-11T09:00:00Z");

    @Container
    static final GenericContainer<?> OPA = new GenericContainer<>("openpolicyagent/opa:1.10.0-static")
            .withCopyFileToContainer(MountableFile.forHostPath(Path.of("../../policy/recanta/retrieval.rego")),
                    "/policy/retrieval.rego")
            .withCommand("run", "--server", "--addr", ":8181", "/policy/retrieval.rego")
            .withExposedPorts(8181)
            .waitingFor(Wait.forHttp("/health").forPort(8181));

    static OpaPolicyEngine engine(String url) {
        return new OpaPolicyEngine(RestClient.builder().baseUrl(url).build());
    }

    static GrantView grant(String id, Set<String> purposes, Set<String> models, int level, Instant expiresAt) {
        return new GrantView(id, "acme", "bot", Set.of("spc_1"), purposes, level, "MASKED", models, 8, expiresAt,
                "ACTIVE", null, NOW);
    }

    @Test
    void decidesEveryGrantOfTheRequest() {
        OpaPolicyEngine engine = engine("http://" + OPA.getHost() + ":" + OPA.getMappedPort(8181));
        Instant later = NOW.plusSeconds(3600);

        Map<String, PolicyVerdict> verdicts = engine.evaluate("support", ModelUse.of("bielik-11b", "local"), List.of(
                grant("g_ok", Set.of("support"), Set.of(), 2, later),
                grant("g_purpose", Set.of("marketing"), Set.of(), 2, later),
                grant("g_model", Set.of("support"), Set.of("llama-3.3-70b"), 2, later),
                grant("g_expired", Set.of("support"), Set.of(), 2, NOW)), NOW);

        assertThat(verdicts).containsEntry("g_ok", PolicyVerdict.allow(2))
                .containsEntry("g_purpose", PolicyVerdict.deny(DenialReason.PURPOSE_NOT_ALLOWED))
                .containsEntry("g_model", PolicyVerdict.deny(DenialReason.MODEL_NOT_ALLOWED))
                .containsEntry("g_expired", PolicyVerdict.deny(DenialReason.NO_GRANT));
        assertThat(engine.evaluate("support", ModelUse.of("gpt", "external"),
                List.of(grant("g_ok", Set.of("support"), Set.of(), 3, later)), NOW))
                .containsEntry("g_ok", PolicyVerdict.allow(1));
    }

    @Test
    void failsWhenOpaIsGone() {
        assertThatThrownBy(() -> engine("http://127.0.0.1:1").evaluate("support", ModelUse.of(null, null),
                List.of(grant("g", Set.of("support"), Set.of(), 1, NOW.plusSeconds(60))), NOW))
                .isInstanceOf(PolicyUnavailableException.class);
    }
}
