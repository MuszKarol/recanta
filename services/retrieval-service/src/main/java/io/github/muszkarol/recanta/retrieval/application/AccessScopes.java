package io.github.muszkarol.recanta.retrieval.application;

import io.github.muszkarol.recanta.commons.context.CallerContext;
import io.github.muszkarol.recanta.retrieval.domain.ModelUse;
import java.util.Collection;

/** What a request may read; throws {@code RetrievalDenied} with the reason when it may read nothing. */
public interface AccessScopes {

    AccessScope resolve(CallerContext caller, String requiredScope, ModelUse model, Collection<String> requestedSpaces);
}
