package com.recanta.indexing;

import com.recanta.commons.events.DomainEventPublisher;
import com.recanta.commons.models.ModelGatewayClient;
import com.recanta.commons.storage.ObjectStorage;
import com.recanta.indexing.chunking.RecursiveChunker;
import com.recanta.indexing.embedding.Embedder;
import com.recanta.indexing.embedding.GatewayEmbedder;
import com.recanta.indexing.index.ChunkIndex;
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
