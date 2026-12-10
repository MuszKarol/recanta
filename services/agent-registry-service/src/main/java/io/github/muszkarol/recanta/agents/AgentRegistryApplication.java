package io.github.muszkarol.recanta.agents;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AgentRegistryApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentRegistryApplication.class, args);
    }
}
