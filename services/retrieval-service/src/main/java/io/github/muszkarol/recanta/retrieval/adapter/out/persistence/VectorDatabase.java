package io.github.muszkarol.recanta.retrieval.adapter.out.persistence;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import io.github.muszkarol.recanta.commons.tenancy.TenantAwareDataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * Read-only connection to the vector database of indexing-service. Not exposed as a DataSource bean, so the
 * service's own database keeps Spring Boot's auto-configuration, Flyway and transactions.
 */
public class VectorDatabase implements AutoCloseable {

    private final HikariDataSource dataSource;
    private final JdbcClient jdbc;

    public VectorDatabase(String url, String username, String password, int poolSize) {
        HikariConfig config = new HikariConfig();
        config.setPoolName("vector-db");
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setMaximumPoolSize(poolSize);
        config.setReadOnly(true);
        config.setInitializationFailTimeout(-1);
        this.dataSource = new HikariDataSource(config);
        this.jdbc = JdbcClient.create(new TenantAwareDataSource(dataSource));
    }

    public JdbcClient jdbc() {
        return jdbc;
    }

    @Override
    public void close() {
        dataSource.close();
    }
}
