package io.github.muszkarol.recanta.commons.authz;

import java.net.http.HttpClient;
import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@AutoConfiguration
@EnableConfigurationProperties(OpenFgaProperties.class)
@ConditionalOnProperty({"recanta.openfga.api-url", "recanta.openfga.store-id"})
public class OpenFgaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    Relations openFgaRelations(OpenFgaProperties props, RestClient.Builder builder) {
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(props.timeoutOrDefault()).build());
        factory.setReadTimeout(props.timeoutOrDefault());
        RestClient client = builder.clone().baseUrl(String.valueOf(props.apiUrl())).requestFactory(factory).build();
        return new OpenFgaRelations(client, String.valueOf(props.storeId()), props.authorizationModelId(),
                Clock.systemUTC());
    }
}
