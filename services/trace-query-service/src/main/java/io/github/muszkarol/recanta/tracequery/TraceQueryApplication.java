package io.github.muszkarol.recanta.tracequery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(TraceQueryProperties.class)
public class TraceQueryApplication {

    public static void main(String[] args) {
        SpringApplication.run(TraceQueryApplication.class, args);
    }
}
