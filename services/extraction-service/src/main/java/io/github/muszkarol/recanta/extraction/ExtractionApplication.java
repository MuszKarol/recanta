package io.github.muszkarol.recanta.extraction;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(ExtractionProperties.class)
public class ExtractionApplication {

    public static void main(String[] args) {
        SpringApplication.run(ExtractionApplication.class, args);
    }
}
