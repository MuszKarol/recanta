package io.github.muszkarol.recanta.trace.chain;

public record ChainedRecord(UsageRecord record, long seq, String prevHash, String hash) {}
