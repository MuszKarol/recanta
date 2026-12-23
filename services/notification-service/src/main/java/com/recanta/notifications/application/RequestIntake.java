package com.recanta.notifications.application;

import com.recanta.commons.context.Ids;
import com.recanta.contracts.events.NotificationRequested;
import com.recanta.notifications.domain.Dispatch;
import com.recanta.notifications.domain.DispatchStatus;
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
