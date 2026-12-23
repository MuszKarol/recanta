package com.recanta.tracequery;

import com.recanta.commons.audit.AuditClient;
import com.recanta.commons.authz.Relations;
import com.recanta.commons.tenancy.TenantAwareDataSource;
import com.recanta.tracequery.usage.JdbcUsageReader;
import com.recanta.tracequery.usage.TraceQueries;
import com.recanta.tracequery.usage.UsageReader;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * The service's own database holds only the outbox that carries its audit events. The trace database is a
 * second, read-only pool kept out of the context so it never becomes the primary data source.
 */
@Configuration(proxyBeanMethods = false)
class TraceQueryConfiguration {

    @Bean(destroyMethod = "close")
    TraceSource traceSource(TraceQueryProperties p) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("trace-source");
        config.setJdbcUrl(p.source().url());
        config.setUsername(p.source().username());
        config.setPassword(p.source().password());
        config.setMaximumPoolSize(p.source().poolSize());
        config.setReadOnly(true);
        return new TraceSource(new HikariDataSource(config));
    }

    @Bean
    UsageReader usageReader(TraceSource source) {
        return new JdbcUsageReader(JdbcClient.create(new TenantAwareDataSource(source.pool())));
    }

    @Bean
    TraceQueries traceQueries(UsageReader reader, Relations relations, AuditClient audit, TraceQueryProperties p,
            Clock clock) {
        return new TraceQueries(reader, relations, audit, clock, p.maxRows(), p.maxStatsRange(), p.topEntries());
    }

    record TraceSource(HikariDataSource pool) implements AutoCloseable {

        @Override
        public void close() {
            pool.close();
        }
    }
}
