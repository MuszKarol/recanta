package com.recanta.audit;

import com.recanta.audit.log.AuditAnchoring;
import com.recanta.audit.log.AuditLog;
import com.recanta.audit.log.AuditStore;
import com.recanta.audit.log.AuditVerifier;
import com.recanta.audit.log.JdbcAuditStore;
import com.recanta.audit.query.AuditQueries;
import com.recanta.commons.schedule.PostgresClusterLock;
import com.recanta.commons.storage.ObjectStorage;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class AuditConfiguration {

    @Bean
    AuditStore auditStore(JdbcClient jdbc, JsonMapper json, Clock clock) {
        return new JdbcAuditStore(jdbc, json, clock);
    }

    @Bean
    AuditLog auditLog(AuditStore store, Clock clock) {
        return new AuditLog(store, clock);
    }

    @Bean
    AuditVerifier auditVerifier(AuditStore store, ObjectStorage storage, JsonMapper json) {
        return new AuditVerifier(store, storage, json);
    }

    @Bean
    AuditAnchoring auditAnchoring(AuditStore store, ObjectStorage storage, AuditProperties p, JsonMapper json,
            Clock clock, DataSource dataSource) {
        return new AuditAnchoring(store, storage, p.anchorBucket(), p.maxBatch(), json, clock,
                new PostgresClusterLock(dataSource));
    }

    @Bean
    AuditQueries auditQueries(AuditStore store, AuditLog log, AuditVerifier verifier, AuditProperties p,
            Clock clock) {
        return new AuditQueries(store, log, verifier, p.maxQueryRows(), clock);
    }
}
