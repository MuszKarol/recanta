package com.recanta.retrieval.application;

import com.recanta.commons.context.CallerContext;
import com.recanta.retrieval.domain.ModelUse;
import java.util.Collection;
import java.util.List;

/** What a request may read; throws {@code RetrievalDenied} with the reason when it may read nothing. */
public interface AccessScopes {

    AccessScope resolve(CallerContext caller, String requiredScope, ModelUse model, Collection<String> requestedSpaces);

    /**
     * What {@code subject} may read now, for a service working on its behalf without its token.
     * {@code subject} carries the scopes its token would have had.
     */
    default AccessScope simulate(CallerContext subject, String requiredScope, ModelUse model, String reason) {
        return resolve(subject, requiredScope, model, List.of());
    }
}
