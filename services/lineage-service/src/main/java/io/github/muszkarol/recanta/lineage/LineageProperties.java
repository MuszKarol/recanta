package io.github.muszkarol.recanta.lineage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param defaultDepth how many times answers that became documents are followed when the scope does not say
 * @param maxDepth     upper bound a scope may ask for
 * @param maxPageSize  largest page of exposures served at once
 */
@ConfigurationProperties("recanta.lineage")
public record LineageProperties(int defaultDepth, int maxDepth, int maxPageSize) {

    public LineageProperties {
        defaultDepth = defaultDepth <= 0 ? 3 : defaultDepth;
        maxDepth = maxDepth <= 0 ? 5 : maxDepth;
        maxPageSize = maxPageSize <= 0 ? 500 : maxPageSize;
        if (defaultDepth > maxDepth) {
            throw new IllegalArgumentException("defaultDepth exceeds maxDepth");
        }
    }
}
