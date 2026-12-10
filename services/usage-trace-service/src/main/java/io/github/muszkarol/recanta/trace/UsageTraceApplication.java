package io.github.muszkarol.recanta.trace;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(UsageTraceProperties.class)
public class UsageTraceApplication {

    public static void main(String[] args) {
        SpringApplication.run(UsageTraceApplication.class, args);
    }
}
