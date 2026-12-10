package io.github.muszkarol.recanta.retrieval.adapter.out.messaging;

import io.github.muszkarol.recanta.commons.events.EventCodec;
import io.github.muszkarol.recanta.commons.events.EventEnvelope;
import io.github.muszkarol.recanta.commons.events.Topics;
import io.github.muszkarol.recanta.contracts.events.KnowledgeUsageEvent;
import io.github.muszkarol.recanta.retrieval.application.port.out.UsageNotRecordedException;
import io.github.muszkarol.recanta.retrieval.application.port.out.UsagePublisher;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.SendResult;

/**
 * Usage events go straight to Kafka, not through the outbox: the answer must wait for the broker when the
 * content is classified. Keyed by tenant so each partition keeps one hash chain order.
 */
public class KafkaUsagePublisher implements UsagePublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaUsagePublisher.class);

    private final KafkaTemplate<String, String> kafka;
    private final EventCodec codec;
    private final Duration timeout;
    private final Counter failures;

    public KafkaUsagePublisher(KafkaTemplate<String, String> kafka, EventCodec codec, Duration timeout,
            MeterRegistry meters) {
        this.kafka = kafka;
        this.codec = codec;
        this.timeout = timeout;
        this.failures = Counter.builder("recanta.usage.publish.failures").register(meters);
    }

    @Override
    public void publish(KnowledgeUsageEvent event, boolean failClosed) {
        String tenant = event.caller().tenantId();
        String json = codec.encode(EventEnvelope.of("knowledge.usage", tenant, event.traceId(), event,
                event.occurredAt()));
        CompletableFuture<SendResult<String, String>> send = kafka.send(Topics.KNOWLEDGE_USAGE, tenant, json);
        if (!failClosed) {
            send.whenComplete((result, error) -> {
                if (error != null) {
                    failures.increment();
                    log.error("Usage event {} not recorded", event.requestId(), error);
                }
            });
            return;
        }
        try {
            send.get(timeout.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            failures.increment();
            throw new UsageNotRecordedException("Interrupted while recording usage", e);
        } catch (ExecutionException | TimeoutException e) {
            failures.increment();
            throw new UsageNotRecordedException("Usage event " + event.requestId() + " not acknowledged", e);
        }
    }
}
