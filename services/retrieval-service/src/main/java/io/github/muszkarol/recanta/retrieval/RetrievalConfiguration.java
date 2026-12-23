package io.github.muszkarol.recanta.retrieval;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.models.ModelGatewayClient;
import io.github.muszkarol.recanta.commons.tracing.TraceIds;
import io.github.muszkarol.recanta.retrieval.adapter.out.embedding.GatewayQueryEmbedder;
import io.github.muszkarol.recanta.retrieval.adapter.out.messaging.KafkaUsagePublisher;
import io.github.muszkarol.recanta.retrieval.adapter.out.persistence.JdbcChunkSearch;
import io.github.muszkarol.recanta.retrieval.adapter.out.persistence.VectorDatabase;
import io.github.muszkarol.recanta.retrieval.application.AccessResolver;
import io.github.muszkarol.recanta.retrieval.application.AccessScopes;
import io.github.muszkarol.recanta.retrieval.application.AllowedSpacesCache;
import io.github.muszkarol.recanta.retrieval.application.ContainmentService;
import io.github.muszkarol.recanta.retrieval.application.GrantProjection;
import io.github.muszkarol.recanta.retrieval.application.GrantService;
import io.github.muszkarol.recanta.retrieval.application.RetrievalService;
import io.github.muszkarol.recanta.retrieval.application.RetrievalSettings;
import io.github.muszkarol.recanta.retrieval.application.port.out.AccessGraph;
import io.github.muszkarol.recanta.retrieval.application.port.out.ChunkSearch;
import io.github.muszkarol.recanta.retrieval.application.port.out.ContainmentStore;
import io.github.muszkarol.recanta.retrieval.application.port.out.GrantRepository;
import io.github.muszkarol.recanta.retrieval.application.port.out.QueryEmbedder;
import io.github.muszkarol.recanta.retrieval.application.port.out.UsagePublisher;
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
