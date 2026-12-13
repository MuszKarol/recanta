package io.github.muszkarol.recanta.models;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class ModelGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(ModelGatewayApplication.class, args);
    }
}
