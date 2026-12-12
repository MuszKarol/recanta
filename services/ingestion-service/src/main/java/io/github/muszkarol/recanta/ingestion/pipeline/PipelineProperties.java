package io.github.muszkarol.recanta.ingestion.pipeline;

import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("recanta.pipeline")
public record PipelineProperties(
        @Nullable Duration stageTimeout,
        @Nullable Duration reviewTimeout,
        @Nullable Duration abandonAfter,
        @Nullable Temporal temporal) {

    public record Temporal(boolean enabled, @Nullable String target, @Nullable String namespace,
            @Nullable String taskQueue) {

        public Temporal {
            target = target == null ? "localhost:7233" : target;
            namespace = namespace == null ? "default" : namespace;
            taskQueue = taskQueue == null ? "document-pipeline" : taskQueue;
        }
    }

    public PipelineProperties {
        stageTimeout = stageTimeout == null ? Duration.ofMinutes(30) : stageTimeout;
        reviewTimeout = reviewTimeout == null ? Duration.ofHours(72) : reviewTimeout;
        abandonAfter = abandonAfter == null ? Duration.ofDays(30) : abandonAfter;
        temporal = temporal == null ? new Temporal(false, null, null, null) : temporal;
    }
}
