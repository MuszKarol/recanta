import { Recall } from '../app/core/api/recalls';

/** A recall as the API returns it, waiting for approval. */
export function recall(overrides: Partial<Recall> = {}): Recall {
  return {
    recallId: 'rcl_1',
    tenantId: 'acme',
    type: 'ERROR',
    severity: 'HIGH',
    reason: 'Wrong refund period',
    scope: {
      versionIds: ['ver_1'],
      documentIds: [],
      spaceIds: [],
      agentIds: [],
      from: null,
      to: null,
    },
    replacementVersionId: null,
    openedBy: 'olga',
    openedAt: '2026-12-01T10:00:00Z',
    awarenessAt: '2026-12-01T09:00:00Z',
    status: 'ASSESSED',
    impactId: 'imp_1',
    impactHash: 'a'.repeat(64),
    spaceIds: ['spc_1'],
    approvals: [],
    notificationsApprovedBy: null,
    closedBy: null,
    closeReason: null,
    updatedAt: '2026-12-01T10:00:00Z',
    ...overrides,
  };
}
