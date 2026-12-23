package io.github.muszkarol.recanta.privacy.processing;

public interface ProcessingStore {

    boolean isProcessed(String tenantId, String versionId);

    void save(ProcessingResult result);
}
