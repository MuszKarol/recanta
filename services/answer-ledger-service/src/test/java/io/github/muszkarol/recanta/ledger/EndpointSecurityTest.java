package io.github.muszkarol.recanta.ledger;

import io.github.muszkarol.recanta.commons.security.RecantaSecurityAutoConfiguration;
import io.github.muszkarol.recanta.commons.testing.EndpointSecurityContract;
import io.github.muszkarol.recanta.ledger.answer.AnswerService;
import io.github.muszkarol.recanta.ledger.content.AnswerContents;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptIssuer;
import java.time.Clock;
import java.util.Set;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@WebMvcTest
@ImportAutoConfiguration(RecantaSecurityAutoConfiguration.class)
class EndpointSecurityTest extends EndpointSecurityContract {

    @MockitoBean
    AnswerContents answerContents;

    @MockitoBean
    AnswerService answerService;

    @MockitoBean
    Clock clock;

    @MockitoBean
    ReceiptIssuer receiptIssuer;

    @MockitoBean
    JwtDecoder decoder;

    @Override
    protected JwtDecoder decoder() {
        return decoder;
    }

    @Override
    protected int expectedEndpoints() {
        return 4;
    }

    @Override
    protected Set<String> tenantIndependentPatterns() {
        return Set.of("/api/knowledge/receipts/keys");
    }
}
