package io.github.muszkarol.recanta.trace;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.trace.chain.ChainMaintenance;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.JdbcTraceStore;
import io.github.muszkarol.recanta.trace.chain.TraceRecorder;
import io.github.muszkarol.recanta.trace.chain.TraceStore;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
import io.github.muszkarol.recanta.trace.ledger.AnswerService;
import io.github.muszkarol.recanta.trace.ledger.AnswerStore;
import io.github.muszkarol.recanta.trace.ledger.JdbcAnswerStore;
import io.github.muszkarol.recanta.trace.query.TraceQueryService;
import io.github.muszkarol.recanta.trace.receipt.LocalEd25519Signer;
import io.github.muszkarol.recanta.trace.receipt.OpenBaoTransitSigner;
import io.github.muszkarol.recanta.trace.receipt.ReceiptIssuer;
import io.github.muszkarol.recanta.trace.receipt.ReceiptSigner;
import java.time.Clock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class UsageTraceConfiguration {

    private static final Logger log = LoggerFactory.getLogger(UsageTraceConfiguration.class);

    @Bean
    TraceStore traceStore(JdbcClient jdbc, Clock clock) {
        return new JdbcTraceStore(jdbc, clock);
    }

    @Bean
    TraceRecorder traceRecorder(TraceStore store, Clock clock) {
        return new TraceRecorder(store, clock);
    }

    @Bean
    UsageIngestService usageIngestService(TraceRecorder recorder) {
        return new UsageIngestService(recorder);
    }

    @Bean
    ChainVerifier chainVerifier(TraceStore store) {
        return new ChainVerifier(store);
    }

    @Bean
    ChainMaintenance chainMaintenance(TraceStore store, ObjectStorage storage, UsageTraceProperties p, Clock clock) {
        return new ChainMaintenance(store, storage, p.anchorBucket(), p.retention(), clock);
    }

    @Bean
    AnswerStore answerStore(JdbcClient jdbc) {
        return new JdbcAnswerStore(jdbc);
    }

    @Bean
    ReceiptSigner receiptSigner(UsageTraceProperties p, RestClient.Builder http) {
        UsageTraceProperties.OpenBao bao = p.openbao();
        if (bao != null && bao.url() != null && !bao.url().isBlank()) {
            String key = bao.key() == null ? "recanta-receipts" : bao.key();
            return new OpenBaoTransitSigner(http.clone().baseUrl(bao.url())
                    .defaultHeader("X-Vault-Token", bao.token() == null ? "" : bao.token()).build(), key);
        }
        UsageTraceProperties.Signing s = p.signing();
        String keyId = s == null || s.keyId() == null ? "local-1" : s.keyId();
        if (s != null && s.privateKey() != null && !s.privateKey().isBlank() && s.publicKey() != null) {
            return LocalEd25519Signer.fromBase64(keyId, s.privateKey(), s.publicKey());
        }
        log.warn("No receipt signing key configured; using an ephemeral key. Receipts will not verify after restart.");
        return LocalEd25519Signer.generate("ephemeral");
    }

    @Bean
    ReceiptIssuer receiptIssuer(ReceiptSigner signer, JsonMapper json) {
        return new ReceiptIssuer(signer, json);
    }

    @Bean
    AnswerService answerService(AnswerStore answers, TraceStore trace, TraceRecorder recorder,
            ReceiptIssuer receipts, DomainEventPublisher events, PlatformTransactionManager txManager,
            UsageTraceProperties p, Clock clock) {
        return new AnswerService(answers, trace, recorder, receipts, events, new TransactionTemplate(txManager),
                p.requestWait(), clock);
    }

    @Bean
    TraceQueryService traceQueryService(TraceStore store, ChainVerifier verifier, Relations relations,
            AuditClient audit, UsageTraceProperties p, Clock clock) {
        return new TraceQueryService(store, verifier, relations, audit, clock, p.maxQueryRows());
    }
}
