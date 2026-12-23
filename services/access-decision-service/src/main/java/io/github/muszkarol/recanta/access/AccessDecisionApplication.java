package io.github.muszkarol.recanta.access;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AccessDecisionApplication {

    public static void main(String[] args) {
        SpringApplication.run(AccessDecisionApplication.class, args);
    }
}
