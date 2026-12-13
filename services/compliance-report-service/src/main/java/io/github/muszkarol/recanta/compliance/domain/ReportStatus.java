package io.github.muszkarol.recanta.compliance.domain;

/**
 * PENDING waits for the recall's reach; NOT_APPLICABLE means no personal data in it; DRAFT is open for the DPO;
 * DECIDED is final.
 */
public enum ReportStatus { PENDING, NOT_APPLICABLE, DRAFT, DECIDED }
