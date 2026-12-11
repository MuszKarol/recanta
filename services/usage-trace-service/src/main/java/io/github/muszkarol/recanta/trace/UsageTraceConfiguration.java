package io.github.muszkarol.recanta.trace;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.trace.chain.ChainMaintenance;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.CitationRecorder;
import io.github.muszkarol.recanta.trace.chain.JdbcTraceStore;
import io.github.muszkarol.recanta.trace.chain.TraceRecorder;
import io.github.muszkarol.recanta.trace.chain.TraceStore;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
import io.github.muszkarol.recanta.trace.query.TraceQueryService;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

@Configuration(proxyBeanMethods = false)
class UsageTraceConfiguration {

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
    CitationRecorder citationRecorder(TraceStore store, TraceRecorder recorder) {
        return new CitationRecorder(store, recorder);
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
    TraceQueryService traceQueryService(TraceStore store, ChainVerifier verifier, Relations relations,
            AuditClient audit, UsageTraceProperties p, Clock clock) {
        return new TraceQueryService(store, verifier, relations, audit, clock, p.maxQueryRows());
    }
}
