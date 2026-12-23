package com.recanta.access.adapter.messaging;

import com.recanta.access.application.AccessProjection;
import com.recanta.commons.events.EventCodec;
import com.recanta.commons.events.Topics;
import com.recanta.contracts.events.AgentChanged;
import com.recanta.contracts.events.GrantChanged;
import com.recanta.contracts.events.KnowledgeRecalled;
import com.recanta.contracts.events.SpaceStatusChanged;
import com.recanta.contracts.events.VersionPublished;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** The copies are shared by all pods; each pod clears its own OpenFGA cache in its own consumer group. */
@Component
class AccessEventListener {

    private static final String CONSUMER = "access-decision-service";
    private static final Logger log = LoggerFactory.getLogger(AccessEventListener.class);

    private final EventCodec codec;
    private final AccessProjection projection;

    AccessEventListener(EventCodec codec, AccessProjection projection) {
        this.codec = codec;
        this.projection = projection;
    }

    @KafkaListener(topics = Topics.GRANT_CHANGED, groupId = CONSUMER)
    void onGrantChanged(String message) {
        GrantChanged e = codec.decode(message, GrantChanged.class).payload();
        if (!projection.on(e)) {
            log.warn("grant.changed for {} has no terms and was not copied", e.grantId());
        }
    }

    @KafkaListener(topics = Topics.AGENT_CHANGED, groupId = CONSUMER)
    void onAgentChanged(String message) {
        projection.on(codec.decode(message, AgentChanged.class).payload());
    }

    @KafkaListener(topics = Topics.SPACE_STATUS_CHANGED, groupId = CONSUMER)
    void onSpaceStatus(String message) {
        projection.on(codec.decode(message, SpaceStatusChanged.class).payload());
    }

    @KafkaListener(topics = Topics.KNOWLEDGE_RECALLED, groupId = CONSUMER)
    void onRecalled(String message) {
        projection.on(codec.decode(message, KnowledgeRecalled.class).payload());
    }

    @KafkaListener(topics = Topics.VERSION_PUBLISHED, groupId = CONSUMER)
    void onVersionPublished(String message) {
        projection.on(codec.decode(message, VersionPublished.class).payload());
    }

    @KafkaListener(topics = {Topics.GRANT_CHANGED, Topics.AGENT_CHANGED}, groupId = "${recanta.access.cache-group}",
            properties = "auto.offset.reset=latest")
    void clearCache(String message) {
        projection.clearCache();
    }
}
