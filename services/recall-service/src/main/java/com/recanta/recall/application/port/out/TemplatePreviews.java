package com.recanta.recall.application.port.out;

import com.recanta.contracts.model.RecallType;
import com.recanta.recall.application.NotificationTemplates;
import java.util.Map;

/** notification-service renders its approved template for a recall type. */
public interface TemplatePreviews {

    NotificationTemplates.Message preview(String tenantId, RecallType type, Map<String, String> values);
}
