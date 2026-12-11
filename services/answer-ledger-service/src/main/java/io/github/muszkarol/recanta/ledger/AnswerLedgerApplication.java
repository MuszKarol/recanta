package io.github.muszkarol.recanta.ledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties(LedgerProperties.class)
public class AnswerLedgerApplication {

    public static void main(String[] args) {
        SpringApplication.run(AnswerLedgerApplication.class, args);
    }
}
