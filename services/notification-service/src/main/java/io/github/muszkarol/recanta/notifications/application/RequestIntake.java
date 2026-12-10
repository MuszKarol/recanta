package io.github.muszkarol.recanta.notifications.application;

import io.github.muszkarol.recanta.commons.context.Ids;
import io.github.muszkarol.recanta.contracts.events.NotificationRequested;
import io.github.muszkarol.recanta.notifications.domain.Dispatch;
import io.github.muszkarol.recanta.notifications.domain.DispatchStatus;
import java.time.Clock;
import java.time.Instant;

/** Turns a request from recall-service into a pending dispatch; a redelivered request changes nothing. */
public class RequestIntake {

    private final NotificationPorts.DispatchStore dispatches;
    private final Clock clock;

    public RequestIntake(NotificationPorts.DispatchStore dispatches, Clock clock) {
        this.dispatches = dispatches;
        this.clock = clock;
    }

    public boolean on(NotificationRequested r) {
        Instant now = clock.instant();
        return dispatches.insert(new Dispatch(Ids.newId("ndp", now), r.tenantId(), r.notificationId(), r.recallId(),
                r.recipientId(), r.kind(), r.recallType(), r.severity(), r.values(), DispatchStatus.PENDING, null, 0,
                now, null, now, null));
    }
}
