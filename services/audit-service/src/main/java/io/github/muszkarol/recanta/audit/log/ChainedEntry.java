package io.github.muszkarol.recanta.audit.log;

import java.time.Instant;

public record ChainedEntry(AuditEntry entry, long seq, Instant recordedAt, String prevHash, String hash) {}
