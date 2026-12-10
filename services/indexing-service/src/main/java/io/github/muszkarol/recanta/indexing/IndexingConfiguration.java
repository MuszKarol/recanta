package io.github.muszkarol.recanta.indexing;

import io.github.muszkarol.recanta.commons.events.DomainEventPublisher;
import io.github.muszkarol.recanta.commons.models.ModelGatewayClient;
import io.github.muszkarol.recanta.commons.storage.ObjectStorage;
import io.github.muszkarol.recanta.indexing.chunking.RecursiveChunker;
import io.github.muszkarol.recanta.indexing.embedding.Embedder;
import io.github.muszkarol.recanta.indexing.embedding.GatewayEmbedder;
import io.github.muszkarol.recanta.indexing.index.ChunkIndex;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class IndexingConfiguration {

    @Bean
    Embedder embedder(ModelGatewayClient gateway, @Value("${recanta.indexing.embedding-model:bge-m3}") String name,
            @Value("${recanta.indexing.dimensions:1024}") int dimensions) {
        return new GatewayEmbedder(gateway, name, dimensions);
    }

    @Bean
    IndexingService indexingService(ObjectStorage storage, Embedder embedder, ChunkIndex index,
            DomainEventPublisher events, @Value("${recanta.indexing.chunking:recursive-800}") String chunking,
            @Value("${recanta.indexing.batch-size:32}") int batchSize, Clock clock) {
        return new IndexingService(storage, RecursiveChunker.forStrategy(chunking), embedder, index, events, batchSize,
                clock);
    }
}
