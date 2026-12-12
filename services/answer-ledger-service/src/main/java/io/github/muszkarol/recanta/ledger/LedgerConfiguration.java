package io.github.muszkarol.recanta.ledger;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.crypto.ContentCipher;
import io.github.muszkarol.recanta.commons.crypto.LocalContentCipher;
import io.github.muszkarol.recanta.commons.crypto.OpenBaoContentCipher;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.ledger.answer.AnswerService;
import io.github.muszkarol.recanta.ledger.answer.AnswerStore;
import io.github.muszkarol.recanta.ledger.answer.JdbcAnswerStore;
import io.github.muszkarol.recanta.ledger.content.AnswerContents;
import io.github.muszkarol.recanta.ledger.content.ContentStore;
import io.github.muszkarol.recanta.ledger.content.JdbcContentStore;
import io.github.muszkarol.recanta.ledger.receipt.LocalEd25519Signer;
import io.github.muszkarol.recanta.ledger.receipt.OpenBaoTransitSigner;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptIssuer;
import io.github.muszkarol.recanta.ledger.receipt.ReceiptSigner;
import io.github.muszkarol.recanta.ledger.retrieval.JdbcRetrievalStore;
import io.github.muszkarol.recanta.ledger.retrieval.RetrievalProjection;
import io.github.muszkarol.recanta.ledger.retrieval.RetrievalStore;
import java.time.Clock;
import java.util.Objects;
import java.util.Set;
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
class LedgerConfiguration {

    private static final Logger log = LoggerFactory.getLogger(LedgerConfiguration.class);

    @Bean
    AnswerStore answerStore(JdbcClient jdbc) {
        return new JdbcAnswerStore(jdbc);
    }

    @Bean
    RetrievalStore retrievalStore(JdbcClient jdbc) {
        return new JdbcRetrievalStore(jdbc);
    }

    @Bean
    RetrievalProjection retrievalProjection(RetrievalStore store) {
        return new RetrievalProjection(store);
    }

    @Bean
    ReceiptSigner receiptSigner(LedgerProperties p, RestClient.Builder http) {
        LedgerProperties.OpenBao bao = p.openbao();
        if (bao != null && bao.url() != null && !bao.url().isBlank()) {
            String key = bao.key() == null ? "recanta-receipts" : bao.key();
            return new OpenBaoTransitSigner(http.clone().baseUrl(bao.url())
                    .defaultHeader("X-Vault-Token", bao.token() == null ? "" : bao.token()).build(), key);
        }
        LedgerProperties.Signing s = p.signing();
        String keyId = s == null || s.keyId() == null ? "local-1" : s.keyId();
        if (s != null && s.privateKey() != null && !s.privateKey().isBlank() && s.publicKey() != null) {
            return LocalEd25519Signer.fromBase64(keyId, s.privateKey(), s.publicKey());
        }
        log.warn("No receipt signing key configured; using an ephemeral key. Receipts will not verify after restart.");
        return LocalEd25519Signer.generate("ephemeral");
    }

    @Bean
    ContentStore contentStore(JdbcClient jdbc) {
        return new JdbcContentStore(jdbc);
    }

    @Bean
    ContentCipher contentCipher(LedgerProperties p, RestClient.Builder http) {
        LedgerProperties.OpenBao bao = p.openbao();
        LedgerProperties.Content content = Objects.requireNonNull(p.content());
        if (bao != null && bao.url() != null && !bao.url().isBlank()) {
            String prefix = bao.contentKeyPrefix() == null ? "recanta-answers-" : bao.contentKeyPrefix();
            return new OpenBaoContentCipher(http.clone().baseUrl(bao.url())
                    .defaultHeader("X-Vault-Token", bao.token() == null ? "" : bao.token()).build(), prefix);
        }
        if (content.masterKey() != null && !content.masterKey().isBlank()) {
            return LocalContentCipher.fromBase64(content.masterKey(), "answer-content");
        }
        if (!Objects.requireNonNull(content.tenants()).isEmpty()) {
            throw new IllegalStateException("Answer content storage is enabled for " + content.tenants()
                    + " but neither OpenBao nor recanta.ledger.content.master-key is configured");
        }
        return new ContentCipher() {
            @Override
            public String encrypt(String tenantId, String plaintext) {
                throw new IllegalStateException("Answer content storage is not configured");
            }

            @Override
            public String decrypt(String tenantId, String ciphertext) {
                throw new IllegalStateException("Answer content storage is not configured");
            }
        };
    }

    @Bean
    AnswerContents answerContents(ContentStore store, AnswerStore answers, ContentCipher cipher, AuditClient audit,
            LedgerProperties p, Clock clock) {
        LedgerProperties.Content c = Objects.requireNonNull(p.content());
        return new AnswerContents(store, answers, cipher, audit, new AnswerContents.Settings(
                Set.copyOf(Objects.requireNonNull(c.tenants())), Objects.requireNonNull(c.retention()),
                Objects.requireNonNull(c.maxQuestionChars()), Objects.requireNonNull(c.maxAnswerChars())), clock);
    }

    @Bean
    ReceiptIssuer receiptIssuer(ReceiptSigner signer, JsonMapper json) {
        return new ReceiptIssuer(signer, json);
    }

    @Bean
    AnswerService answerService(AnswerStore answers, RetrievalStore retrievals, ReceiptIssuer receipts,
            AnswerContents contents, DomainEventPublisher events, PlatformTransactionManager txManager,
            LedgerProperties p, Clock clock) {
        return new AnswerService(answers, retrievals, receipts, contents, events, new TransactionTemplate(txManager),
                p.requestWait(), clock);
    }
}
