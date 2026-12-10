package io.github.muszkarol.recanta.privacy;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.privacy.detection.InjectionDetector;
import io.github.muszkarol.recanta.privacy.detection.PatternRecognizer;
import io.github.muszkarol.recanta.privacy.detection.PiiAnalyzer;
import io.github.muszkarol.recanta.privacy.detection.PresidioRecognizer;
import io.github.muszkarol.recanta.privacy.detection.Recognizer;
import io.github.muszkarol.recanta.privacy.processing.Anonymizer;
import io.github.muszkarol.recanta.privacy.processing.PiiProcessingService;
import io.github.muszkarol.recanta.privacy.processing.ProcessingStore;
import io.github.muszkarol.recanta.privacy.pseudonym.LocalCrypto;
import io.github.muszkarol.recanta.privacy.pseudonym.OpenBaoTransit;
import io.github.muszkarol.recanta.privacy.pseudonym.PseudonymStore;
import io.github.muszkarol.recanta.privacy.pseudonym.Pseudonymizer;
import io.github.muszkarol.recanta.privacy.pseudonym.ReidentificationService;
import io.github.muszkarol.recanta.privacy.pseudonym.ValueVault;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class PrivacyConfiguration {

    @Bean
    @ConditionalOnProperty("recanta.privacy.openbao.url")
    OpenBaoTransit openBaoTransit(RestClient.Builder builder, @Value("${recanta.privacy.openbao.url}") String url,
            @Value("${recanta.privacy.openbao.token}") String token,
            @Value("${recanta.privacy.openbao.key-prefix:pseudonym-}") String keyPrefix) {
        return new OpenBaoTransit(builder.clone().baseUrl(url).defaultHeader("X-Vault-Token", token).build(),
                keyPrefix);
    }

    /** Development fallback; refuses to start without an explicit key. */
    @Bean
    @ConditionalOnMissingBean(OpenBaoTransit.class)
    LocalCrypto localCrypto(@Value("${recanta.privacy.local-master-key}") String masterKey) {
        return new LocalCrypto(masterKey.getBytes(StandardCharsets.UTF_8));
    }

    @Bean
    PiiAnalyzer piiAnalyzer(RestClient.Builder builder, @Value("${recanta.privacy.presidio.url:}") String presidio,
            @Value("${recanta.privacy.presidio.min-score:0.6}") double minScore) {
        List<Recognizer> recognizers = new ArrayList<>(PatternRecognizer.polishDefaults());
        if (!presidio.isBlank()) {
            recognizers.add(new PresidioRecognizer(builder.clone().baseUrl(presidio).build(), minScore));
        }
        return new PiiAnalyzer(recognizers);
    }

    @Bean
    PiiProcessingService piiProcessingService(ObjectStorage storage, PiiAnalyzer analyzer, Pseudonymizer pseudonymizer,
            ValueVault vault, PseudonymStore pseudonyms, ProcessingStore results, DomainEventPublisher events,
            @Value("${recanta.privacy.anonymized-bucket:recanta-anonymized}") String bucket, Clock clock) {
        return new PiiProcessingService(storage, analyzer, new InjectionDetector(), new Anonymizer(pseudonymizer),
                vault, pseudonyms, results, events, bucket, clock);
    }

    @Bean
    ReidentificationService reidentificationService(Pseudonymizer pseudonymizer, ValueVault vault,
            PseudonymStore store, AuditClient audit, Clock clock) {
        return new ReidentificationService(pseudonymizer, vault, store, audit, clock);
    }
}
