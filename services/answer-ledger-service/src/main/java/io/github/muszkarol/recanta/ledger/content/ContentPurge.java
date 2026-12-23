package io.github.muszkarol.recanta.ledger.content;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
class ContentPurge {

    private static final Logger log = LoggerFactory.getLogger(ContentPurge.class);

    private final AnswerContents contents;

    ContentPurge(AnswerContents contents) {
        this.contents = contents;
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    void purge() {
        int removed = contents.purgeExpired();
        if (removed > 0) {
            log.info("Purged stored content of {} answers past retention", removed);
        }
    }
}
