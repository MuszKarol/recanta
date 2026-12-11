package io.github.muszkarol.recanta.tracequery.usage;

/** Same shape as usage-trace-service's chained record, so clients read both alike. */
public record TraceRow(UsageRow record, long seq, String prevHash, String hash) {}
