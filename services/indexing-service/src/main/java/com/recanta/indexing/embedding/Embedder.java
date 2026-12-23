package com.recanta.indexing.embedding;

import com.recanta.commons.context.Classification;
import java.util.List;

public interface Embedder {

    /** {@code classification} is the document's level; it decides which models may see the texts. */
    List<float[]> embed(List<String> texts, Classification classification);

    String modelName();

    int dimensions();
}
