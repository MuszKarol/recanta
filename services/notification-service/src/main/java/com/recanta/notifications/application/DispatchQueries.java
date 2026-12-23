package com.recanta.notifications.application;

import com.recanta.commons.context.CallerContext;
import com.recanta.notifications.domain.Dispatch;
import com.recanta.notifications.domain.NotificationException;
import com.recanta.notifications.domain.NotificationException.Code;
import java.util.List;

public class DispatchQueries {

    private final NotificationPorts.DispatchStore dispatches;

    public DispatchQueries(NotificationPorts.DispatchStore dispatches) {
        this.dispatches = dispatches;
    }

    public List<Dispatch> forRecall(CallerContext caller, String recallId) {
        if (!caller.hasScope(TemplateService.READ_SCOPE)) {
            throw new NotificationException(Code.FORBIDDEN, "Missing scope " + TemplateService.READ_SCOPE);
        }
        return dispatches.forRecall(caller.tenantId(), recallId);
    }
}
