package com.recanta.indexing.chunking;

public record Chunk(int position, String text, int tokenCount) {}
