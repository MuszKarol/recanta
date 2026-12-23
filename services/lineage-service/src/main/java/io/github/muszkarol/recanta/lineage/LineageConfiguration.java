package io.github.muszkarol.recanta.lineage;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.lineage.graph.GraphProjector;
import io.github.muszkarol.recanta.lineage.graph.JdbcGraphStore;
import io.github.muszkarol.recanta.lineage.impact.ImpactCalculator;
import io.github.muszkarol.recanta.lineage.impact.ImpactService;
import io.github.muszkarol.recanta.lineage.impact.JdbcImpactStore;
import io.github.muszkarol.recanta.lineage.impact.ReportHasher;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.databind.json.JsonMapper;

@Configuration(proxyBeanMethods = false)
class LineageConfiguration {

    @Bean
    JdbcGraphStore graphStore(JdbcClient jdbc, JsonMapper json) {
        return new JdbcGraphStore(jdbc, json);
    }

    @Bean
    GraphProjector graphProjector(JdbcGraphStore graph) {
        return new GraphProjector(graph);
    }

    @Bean
    ImpactService impactService(JdbcGraphStore graph, JdbcClient jdbc, JsonMapper json, AuditClient audit,
            Clock clock, LineageProperties props) {
        return new ImpactService(new ImpactCalculator(graph), new JdbcImpactStore(jdbc, json), new ReportHasher(),
                audit, clock, props.defaultDepth(), props.maxDepth(), props.maxPageSize());
    }
}
