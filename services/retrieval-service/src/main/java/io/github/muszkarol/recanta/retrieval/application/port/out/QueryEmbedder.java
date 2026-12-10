package io.github.muszkarol.recanta.retrieval.application.port.out;

public interface QueryEmbedder {

    float[] embed(String text);
}
