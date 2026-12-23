package com.recanta.indexing.messaging;

import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.Topics;
import com.recanta.contracts.events.DocumentApproved;
import com.recanta.contracts.events.KnowledgeRecalled;
import com.recanta.contracts.events.VersionPublished;
import com.recanta.indexing.IndexingService;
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
