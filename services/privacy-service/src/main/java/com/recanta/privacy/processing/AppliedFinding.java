package com.recanta.privacy.processing;

import com.recanta.privacy.detection.EntityType;

/** @param action PSEUDONYMIZED: replaced by {@code [TYPE:token]} in the anonymized artifact */
public record AppliedFinding(EntityType type, int start, int end, double confidence, String action, String token) {}
