package io.github.muszkarol.recanta.models;

import io.github.muszkarol.recanta.commons.audit.AuditClient;
import io.github.muszkarol.recanta.models.adapter.cache.RedisEmbeddingCache;
import io.github.muszkarol.recanta.models.adapter.client.OllamaModelClient;
import io.github.muszkarol.recanta.models.adapter.client.OpenAiModelClient;
import io.github.muszkarol.recanta.models.adapter.client.TeiModelClient;
import io.github.muszkarol.recanta.models.application.EmbeddingCache;
import io.github.muszkarol.recanta.models.application.GuardedModelInvoker;
import io.github.muszkarol.recanta.models.application.ModelService;
import io.github.muszkarol.recanta.models.domain.ModelCatalog;
import io.github.muszkarol.recanta.models.domain.ModelProtocol;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
class ModelGatewayConfiguration {

    @Bean
    ModelCatalog modelCatalog(ModelGatewayProperties props) {
        return new ModelCatalog(props.specs(), props.localHosts());
    }

    @Bean
    GuardedModelInvoker modelInvoker(ObjectProvider<RestClient.Builder> builders, ModelGatewayProperties props) {
        HttpClient jdk = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(jdk);
        factory.setReadTimeout(props.timeout());
        RestClient http = builders.getIfAvailable(RestClient::builder).requestFactory(factory).build();
        return new GuardedModelInvoker(Map.of(
                ModelProtocol.OLLAMA, new OllamaModelClient(http),
                ModelProtocol.OPENAI, new OpenAiModelClient(http),
                ModelProtocol.TEI, new TeiModelClient(http)));
    }

    @Bean
    ModelService modelService(ModelCatalog catalog, GuardedModelInvoker invoker, AuditClient audit, Clock clock,
            ModelGatewayProperties props, ObjectProvider<RedisConnectionFactory> redis) {
        ModelGatewayProperties.CacheSettings settings = props.embeddingCache();
        EmbeddingCache cache = settings.enabled()
                ? new RedisEmbeddingCache(redis.getObject(), settings.ttl())
                : EmbeddingCache.NONE;
        return new ModelService(catalog, invoker, audit, clock, props.maxBatch(), cache,
                settings.maxClassification());
    }
}
