package io.github.muszkarol.recanta.notifications.adapter.directory;

import io.github.muszkarol.recanta.notifications.application.NotificationPorts;
import io.github.muszkarol.recanta.notifications.domain.Contact;
import java.util.Optional;

/** Without a directory nobody can be reached; every dispatch fails and the recall report lists the person. */
public class NoDirectory implements NotificationPorts.Directory {

    @Override
    public Optional<Contact> contact(String tenantId, String subjectId) {
        return Optional.empty();
    }
}
