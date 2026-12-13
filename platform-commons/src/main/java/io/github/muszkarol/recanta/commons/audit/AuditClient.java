package io.github.muszkarol.recanta.commons.audit;

/** Records audit events emitted by services. */
public interface AuditClient {

    void record(AuditEvent event);
}
