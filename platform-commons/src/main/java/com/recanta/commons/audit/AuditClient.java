package com.recanta.commons.audit;

public interface AuditClient {

    void record(AuditEvent event);
}
