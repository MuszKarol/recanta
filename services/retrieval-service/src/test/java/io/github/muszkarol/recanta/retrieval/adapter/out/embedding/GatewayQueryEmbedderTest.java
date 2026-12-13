package io.github.muszkarol.recanta.retrieval.adapter.out.embedding;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import io.github.muszkarol.recanta.commons.models.ModelGatewayClient;
import io.github.muszkarol.recanta.retrieval.domain.DenialReason;
import io.github.muszkarol.recanta.retrieval.domain.RetrievalDenied;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class GatewayQueryEmbedderTest {

    @Test
    void anUnavailableModelRefusesTheRequestInsteadOfFailingIt() {
        RestClient.Builder builder = RestClient.builder().baseUrl("http://gateway");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(r -> { }).andRespond(withStatus(HttpStatus.BAD_GATEWAY));
        var embedder = new GatewayQueryEmbedder(new ModelGatewayClient(builder.build()), "bge-m3", 1024);

        assertThatThrownBy(() -> embedder.embed("zwrot"))
                .isInstanceOf(RetrievalDenied.class)
                .extracting(e -> ((RetrievalDenied) e).reason()).isEqualTo(DenialReason.EMBEDDING_UNAVAILABLE);
    }
}
