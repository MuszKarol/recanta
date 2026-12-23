package com.recanta.recall.adapter.out.notify;

import com.recanta.recall.application.port.out.RecipientDirectory;
import java.util.Optional;

/** Without a directory every person is notified through export. */
public class NoRecipientDirectory implements RecipientDirectory {

    @Override
    public Optional<String> email(String tenantId, String subjectId) {
        return Optional.empty();
    }
}
