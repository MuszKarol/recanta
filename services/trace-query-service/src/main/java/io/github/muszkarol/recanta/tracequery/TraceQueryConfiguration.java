package io.github.muszkarol.recanta.tracequery;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.commons.authz.Relations;
import io.github.muszkarol.recanta.commons.tenancy.TenantAwareDataSource;
import io.github.muszkarol.recanta.tracequery.usage.JdbcUsageReader;
import io.github.muszkarol.recanta.tracequery.usage.TraceQueries;
import io.github.muszkarol.recanta.tracequery.usage.UsageReader;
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
