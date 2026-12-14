package io.github.muszkarol.recanta.contracts.model;

/** Where a finding sits in the anonymized text: offsets and type only, never the text itself. */
public record PiiSpan(int start, int end, String type) {}
