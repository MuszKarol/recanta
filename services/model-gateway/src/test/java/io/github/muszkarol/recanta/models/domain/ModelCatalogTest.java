package io.github.muszkarol.recanta.models.domain;

import static io.github.muszkarol.recanta.commons.context.Classification.CONFIDENTIAL;
import static io.github.muszkarol.recanta.commons.context.Classification.INTERNAL;
import static io.github.muszkarol.recanta.commons.context.Classification.PUBLIC;
import static io.github.muszkarol.recanta.commons.context.Classification.RESTRICTED;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.muszkarol.recanta.commons.context.Classification;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;

class ModelCatalogTest {

    static final List<String> LOCAL_HOSTS = List.of("localhost", ".svc");

    static ModelSpec model(String id, ModelKind kind, ModelHosting hosting, String url, Classification max) {
        ModelProtocol protocol = kind == ModelKind.RERANK ? ModelProtocol.TEI : ModelProtocol.OPENAI;
        return new ModelSpec(id, kind, hosting, protocol, URI.create(url), null, max, null, null);
    }

    final ModelSpec external = model("gpt", ModelKind.CHAT, ModelHosting.EXTERNAL, "https://api.example.com/v1",
            RESTRICTED);
    final ModelSpec local = model("bielik", ModelKind.CHAT, ModelHosting.LOCAL, "http://vllm.models.svc/v1",
            RESTRICTED);
    final ModelCatalog catalog = new ModelCatalog(List.of(external, local), LOCAL_HOSTS);

    @Test
    void hostingCapsWhatConfigurationAllows() {
        assertThat(external.maxClassification()).isEqualTo(INTERNAL);
        assertThat(external.accepts(INTERNAL)).isTrue();
        assertThat(external.accepts(CONFIDENTIAL)).isFalse();
        assertThat(model("x", ModelKind.CHAT, ModelHosting.LOCAL, "http://localhost", PUBLIC).accepts(INTERNAL))
                .isFalse();
    }

    @Test
    void prefersTheFirstEligibleModel() {
        assertThat(catalog.route(ModelKind.CHAT, null, PUBLIC)).isEqualTo(external);
        assertThat(catalog.route(ModelKind.CHAT, null, RESTRICTED)).isEqualTo(local);
    }

    @Test
    void refusesARequestedModelThatMayNotSeeTheData() {
        assertThatThrownBy(() -> catalog.route(ModelKind.CHAT, "gpt", CONFIDENTIAL))
                .isInstanceOfSatisfying(ModelAccessException.class,
                        e -> assertThat(e.code()).isEqualTo(ModelAccessException.Code.MODEL_NOT_ALLOWED));
        assertThatThrownBy(() -> catalog.route(ModelKind.EMBEDDING, "gpt", PUBLIC))
                .isInstanceOfSatisfying(ModelAccessException.class,
                        e -> assertThat(e.code()).isEqualTo(ModelAccessException.Code.WRONG_KIND));
        assertThatThrownBy(() -> catalog.route(ModelKind.CHAT, "nope", PUBLIC))
                .isInstanceOfSatisfying(ModelAccessException.class,
                        e -> assertThat(e.code()).isEqualTo(ModelAccessException.Code.UNKNOWN_MODEL));
        assertThatThrownBy(() -> catalog.route(ModelKind.RERANK, null, PUBLIC))
                .isInstanceOfSatisfying(ModelAccessException.class,
                        e -> assertThat(e.code()).isEqualTo(ModelAccessException.Code.NO_ELIGIBLE_MODEL));
    }

    @Test
    void anExternalHostCannotBeLabelledLocal() {
        var relabelled = model("gpt", ModelKind.CHAT, ModelHosting.LOCAL, "https://api.example.com/v1", RESTRICTED);
        var lookalike = model("gpt", ModelKind.CHAT, ModelHosting.LOCAL, "https://evil.svc.example.com", RESTRICTED);

        assertThatThrownBy(() -> new ModelCatalog(List.of(relabelled), LOCAL_HOSTS))
                .hasMessageContaining("not a local host");
        assertThatThrownBy(() -> new ModelCatalog(List.of(lookalike), LOCAL_HOSTS))
                .hasMessageContaining("not a local host");
        assertThat(ModelCatalog.isLocal("svc", LOCAL_HOSTS)).isFalse();
    }

    @Test
    void rejectsDuplicatesAndUnsupportedProtocols() {
        assertThatThrownBy(() -> new ModelCatalog(List.of(local, local), LOCAL_HOSTS))
                .hasMessageContaining("Duplicate");
        var ollamaRerank = new ModelSpec("r", ModelKind.RERANK, ModelHosting.LOCAL, ModelProtocol.OLLAMA,
                URI.create("http://localhost"), null, RESTRICTED, null, null);
        assertThatThrownBy(() -> new ModelCatalog(List.of(ollamaRerank), LOCAL_HOSTS))
                .hasMessageContaining("no RERANK API");
    }
}
