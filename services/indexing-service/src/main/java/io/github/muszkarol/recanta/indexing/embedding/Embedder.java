package io.github.muszkarol.recanta.indexing.embedding;

import java.util.List;

public interface Embedder {

    List<float[]> embed(List<String> texts);

    String modelName();

    int dimensions();
}
