package io.github.muszkarol.recanta.knowledge;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param retrievalUrl search, documents and spaces
 * @param ledgerUrl    answers and deliveries
 * @param recallUrl    revocations and their acknowledgements
 */
@ConfigurationProperties("recanta.knowledge")
public record KnowledgeApiProperties(
        String retrievalUrl,
        String ledgerUrl,
        String recallUrl) {}
