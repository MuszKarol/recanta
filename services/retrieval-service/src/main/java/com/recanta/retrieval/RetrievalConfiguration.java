package com.recanta.retrieval;

import com.recanta.commons.audit.AuditClient;
import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.commons.events.EventCodec;
import com.recanta.commons.models.ModelGatewayClient;
import com.recanta.commons.tracing.TraceIds;
import com.recanta.retrieval.adapter.out.embedding.GatewayQueryEmbedder;
import com.recanta.retrieval.adapter.out.messaging.KafkaUsagePublisher;
import com.recanta.retrieval.adapter.out.persistence.JdbcChunkSearch;
import com.recanta.retrieval.adapter.out.persistence.VectorDatabase;
import com.recanta.retrieval.application.AccessResolver;
import com.recanta.retrieval.application.AccessScopes;
import com.recanta.retrieval.application.AllowedSpacesCache;
import com.recanta.retrieval.application.ContainmentService;
import com.recanta.retrieval.application.GrantProjection;
import com.recanta.retrieval.application.GrantService;
import com.recanta.retrieval.application.RetrievalService;
import com.recanta.retrieval.application.RetrievalSettings;
import com.recanta.retrieval.application.port.out.AccessGraph;
import com.recanta.retrieval.application.port.out.ChunkSearch;
import com.recanta.retrieval.application.port.out.ContainmentStore;
import com.recanta.retrieval.application.port.out.GrantRepository;
import com.recanta.retrieval.application.port.out.QueryEmbedder;
import com.recanta.retrieval.application.port.out.UsagePublisher;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.tracing.Tracer;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;

@Configuration(proxyBeanMethods = false)
class RetrievalConfiguration {

    @Bean
    RetrievalSettings retrievalSettings(RetrievalProperties p) {
        return new RetrievalSettings(p.candidates(), p.rrfK(), p.failClosedLevel(), p.accessCacheTtl(),
                p.catalogUrl(), p.models());
    }

    @Bean
    VectorDatabase vectorDatabase(RetrievalProperties p) {
        RetrievalProperties.VectorDb db = p.vectorDb();
        if (db == null) {
            throw new IllegalStateException("recanta.retrieval.vector-db is not configured");
        }
        return new VectorDatabase(db.url(), db.username(), db.password(), db.poolSize());
    }

    @Bean
    ChunkSearch chunkSearch(VectorDatabase vectors) {
        return new JdbcChunkSearch(vectors.jdbc());
    }

    @Bean
    QueryEmbedder queryEmbedder(ModelGatewayClient gateway, RetrievalProperties p) {
        return new GatewayQueryEmbedder(gateway, p.embeddingModel(), p.embeddingDimensions());
    }

    @Bean
    UsagePublisher usagePublisher(KafkaTemplate<String, String> kafka, EventCodec codec, RetrievalProperties p,
            MeterRegistry meters) {
        return new KafkaUsagePublisher(kafka, codec, p.traceTimeout(), meters);
    }

    @Bean
    AllowedSpacesCache allowedSpacesCache(RetrievalSettings settings, Clock clock) {
        return new AllowedSpacesCache(settings.accessCacheTtl(), clock);
    }

    @Bean
    @ConditionalOnProperty(name = "recanta.retrieval.access", havingValue = "embedded", matchIfMissing = true)
    AccessResolver accessResolver(AccessGraph graph, GrantRepository grants, ContainmentStore containment,
            AllowedSpacesCache cache, Clock clock) {
        return new AccessResolver(graph, grants, containment, cache, clock);
    }

    @Bean
    RetrievalService retrievalService(AccessScopes access, ChunkSearch search, QueryEmbedder embedder,
            ContainmentStore containment, UsagePublisher usage, RetrievalSettings settings, AuditClient audit,
            ObjectProvider<Tracer> tracer, Clock clock) {
        return new RetrievalService(access, search, embedder, containment, usage, settings, audit,
                () -> TraceIds.current(tracer.getIfAvailable()), clock);
    }

    @Bean
    @ConditionalOnProperty(name = "recanta.retrieval.grants", havingValue = "embedded", matchIfMissing = true)
    GrantService grantService(GrantRepository grants, AccessGraph graph, DomainEventPublisher events,
            AuditClient audit, AllowedSpacesCache cache, Clock clock) {
        return new GrantService(grants, graph, events, audit, cache, clock);
    }

    @Bean
    @ConditionalOnProperty(name = "recanta.retrieval.grants", havingValue = "service")
    GrantProjection grantProjection(GrantRepository grants) {
        return new GrantProjection(grants);
    }

    @Bean
    ContainmentService containmentService(ContainmentStore store) {
        return new ContainmentService(store);
    }
}
