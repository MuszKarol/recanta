package io.github.muszkarol.recanta.revocations.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.revocations.domain.Delivery;
import io.github.muszkarol.recanta.revocations.domain.FeedException;
import java.util.List;
import org.springframework.transaction.annotation.Transactional;

/** Recent webhook attempts, for the agent owner or the agent itself when a webhook does not arrive. */
@Transactional(readOnly = true)
public class DeliveryQueries {

    public static final String READ_SCOPE = "agents:read";

    private final FeedPorts.DeliveryStore deliveries;
    private final int limit;

    public DeliveryQueries(FeedPorts.DeliveryStore deliveries, int limit) {
        this.deliveries = deliveries;
        this.limit = limit;
    }

    public List<Delivery> recent(CallerContext caller, String agentId) {
        if (!caller.scopes().contains(READ_SCOPE) && !agentId.equals(caller.agentId())) {
            throw new FeedException(FeedException.Code.FORBIDDEN, "Scope " + READ_SCOPE + " is required");
        }
        return deliveries.recent(caller.tenantId(), agentId, limit);
    }
}
