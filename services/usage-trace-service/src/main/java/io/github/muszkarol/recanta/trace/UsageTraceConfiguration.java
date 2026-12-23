package io.github.muszkarol.recanta.trace;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.schedule.PostgresClusterLock;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.trace.chain.ChainAudit;
import io.github.muszkarol.recanta.trace.chain.ChainMaintenance;
import io.github.muszkarol.recanta.trace.chain.ChainVerifier;
import io.github.muszkarol.recanta.trace.chain.CitationRecorder;
import io.github.muszkarol.recanta.trace.chain.JdbcTraceStore;
import io.github.muszkarol.recanta.trace.chain.TraceRecorder;
import io.github.muszkarol.recanta.trace.chain.TraceStore;
import io.github.muszkarol.recanta.trace.chain.UsageIngestService;
import java.time.Clock;
import javax.sql.DataSource;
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
    ChainMaintenance chainMaintenance(TraceStore store, ObjectStorage storage, UsageTraceProperties p, Clock clock,
            DataSource dataSource) {
        return new ChainMaintenance(store, storage, p.anchorBucket(), p.retention(), clock,
                new PostgresClusterLock(dataSource));
    }

    @Bean
    ChainAudit chainAudit(ChainVerifier verifier, AuditClient audit, Clock clock) {
        return new ChainAudit(verifier, audit, clock);
    }
}
