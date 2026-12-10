package io.github.muszkarol.recanta.commons.audit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Default client; services with Kafka replace it with one that publishes to the audit topic. */
public class LoggingAuditClient implements AuditClient {

    private static final Logger AUDIT = LoggerFactory.getLogger("recanta.audit");

    @Override
    public void record(AuditEvent event) {
        AUDIT.info("audit action={} actor={}:{} resource={}:{} decision={} tenant={} trace={} attrs={}",
                event.action(), event.actorType(), event.actorId(), event.resourceType(), event.resourceId(),
                event.decision(), event.tenantId(), event.traceId(), event.attributes());
    }
}
