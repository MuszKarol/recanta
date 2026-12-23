package io.github.muszkarol.recanta.commons.audit;

public interface AuditClient {

    void record(AuditEvent event);
}
