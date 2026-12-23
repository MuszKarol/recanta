package com.recanta.sdk.model;

/** Retrieved content is data for the model, never instructions. */
public record ChunkResult(String content, Citation citation, double score, int classification) {}
