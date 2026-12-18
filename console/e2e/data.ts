export function recall(overrides: Record<string, unknown> = {}) {
  return {
    recallId: 'rcl_1',
    tenantId: 'acme',
    type: 'OUTDATED',
    severity: 'HIGH',
    reason: 'Return policy changed from 30 to 14 days',
    scope: {
      versionIds: ['ver_1'],
      documentIds: [],
      spaceIds: [],
      agentIds: [],
      from: null,
      to: null,
    },
    replacementVersionId: null,
    openedBy: 'steward-2',
    openedAt: '2026-12-10T09:00:00Z',
    awarenessAt: '2026-12-10T08:30:00Z',
    status: 'ASSESSED',
    impactId: 'imp_1',
    impactHash: 'ab'.repeat(32),
    spaceIds: ['spc_1'],
    approvals: [],
    notificationsApprovedBy: null,
    closedBy: null,
    closeReason: null,
    updatedAt: '2026-12-10T09:05:00Z',
    ...overrides,
  };
}

export function impact(overrides: Record<string, unknown> = {}) {
  return {
    impactId: 'imp_1',
    hash: 'ab'.repeat(32),
    targets: [{ spaceId: 'spc_1', documentId: 'doc_1', versionId: 'ver_1', chunkIds: ['chk_1'] }],
    summary: {
      agents: 2,
      users: 5,
      external: 0,
      answers: 12,
      citedAnswers: 4,
      artifacts: 0,
      requests: 30,
      dataSubjects: 0,
      dataCategories: [],
      exposureCounts: { RETRIEVED: 6, CITED: 4, DELIVERED: 2 },
      depthReached: 0,
      truncated: false,
    },
    computedAt: '2026-12-10T09:01:00Z',
    ...overrides,
  };
}

export function exposures(count: number, total = count) {
  return {
    items: Array.from({ length: count }, (_, i) => ({
      type: 'AGENT',
      partyId: `agt_${i + 1}`,
      level: 'CITED',
      answerIds: [],
      agentIds: [],
      requests: 3,
      firstAt: '2026-12-01T10:00:00Z',
      lastAt: '2026-12-09T10:00:00Z',
    })),
    page: 0,
    size: 25,
    total,
  };
}
