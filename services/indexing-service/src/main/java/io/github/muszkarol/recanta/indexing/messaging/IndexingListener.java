package io.github.muszkarol.recanta.indexing.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.DocumentApproved;
import io.github.muszkarol.recanta.contracts.events.KnowledgeRecalled;
import io.github.muszkarol.recanta.contracts.events.VersionPublished;
import io.github.muszkarol.recanta.indexing.IndexingService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
class IndexingListener {

    private final EventCodec codec;
    private final IndexingService indexing;

    IndexingListener(EventCodec codec, IndexingService indexing) {
        this.codec = codec;
        this.indexing = indexing;
    }

    @KafkaListener(topics = Topics.DOCUMENT_APPROVED, groupId = "indexing-service")
    void onApproved(String message) {
        indexing.index(codec.decode(message, DocumentApproved.class).payload());
    }

    @KafkaListener(topics = Topics.VERSION_PUBLISHED, groupId = "indexing-service")
    void onPublished(String message) {
        indexing.published(codec.decode(message, VersionPublished.class).payload());
    }

    @KafkaListener(topics = Topics.KNOWLEDGE_RECALLED, groupId = "indexing-service")
    void onRecalled(String message) {
        indexing.recalled(codec.decode(message, KnowledgeRecalled.class).payload());
    }
}
