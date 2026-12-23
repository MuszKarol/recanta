package io.github.muszkarol.recanta.models.domain;

import java.util.EnumSet;
import java.util.Set;

/** Wire protocol of the model server: Ollama, an OpenAI-compatible API (vLLM, hosted APIs) or Hugging Face TEI. */
public enum ModelProtocol {
    OLLAMA(EnumSet.of(ModelKind.EMBEDDING, ModelKind.CHAT)),
    OPENAI(EnumSet.of(ModelKind.EMBEDDING, ModelKind.CHAT)),
    TEI(EnumSet.of(ModelKind.EMBEDDING, ModelKind.RERANK));

    private final Set<ModelKind> kinds;

    ModelProtocol(Set<ModelKind> kinds) {
        this.kinds = kinds;
    }

    public boolean supports(ModelKind kind) {
        return kinds.contains(kind);
    }
}
