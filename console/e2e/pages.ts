import type { AuditEntry } from '../src/app/core/api/audit';
import type { Facts, ReportView } from '../src/app/core/api/breach-reports';
import type { DocumentDetails, KnowledgeSpace } from '../src/app/core/api/catalog';
import type { Connection, Source } from '../src/app/core/api/connectors';
import type { Grant } from '../src/app/core/api/grants';
import type { NotificationTemplate } from '../src/app/core/api/notifications';
import type { ListedRun } from '../src/app/core/api/pipeline';
import type { RemediationRun } from '../src/app/core/api/remediations';
import type { ReviewItem } from '../src/app/core/api/reviews';
import type { UsageStats } from '../src/app/core/api/trace';
import { exposures, impact, recall } from './data';
import { FakeApi } from './fixtures';

const AT = '2026-12-10T09:00:00Z';

const space: KnowledgeSpace = {
  id: 'spc_1',
  name: 'Customer support handbook',
  ownerId: 'steward-2',
  defaultClassification: 'INTERNAL',
  anonymizationProfile: 'default',
  retentionDays: 365,
  reviewPolicy: { reviewRequired: true, autoApproveMax: 'PUBLIC' },
  frozen: false,
  createdAt: AT,
};

const document: DocumentDetails = {
  document: {
    id: 'doc_1',
    spaceId: 'spc_1',
    title: 'Returns policy',
    source: 'returns-v2.txt',
    tags: ['returns'],
    activeVersionId: 'ver_1',
    createdAt: AT,
  },
  spaceName: space.name,
  versions: [
    {
      id: 'ver_2',
      documentId: 'doc_1',
      number: 2,
      sha256: 'a'.repeat(64),
      status: 'IN_REVIEW',
      classification: 'INTERNAL',
      createdBy: 'steward-1',
      createdAt: AT,
      updatedAt: AT,
      recallId: null,
      replacementVersionId: null,
    },
    {
      id: 'ver_1',
      documentId: 'doc_1',
      number: 1,
      sha256: 'b'.repeat(64),
      status: 'RECALLED',
      classification: 'INTERNAL',
      createdBy: 'steward-2',
      createdAt: AT,
      updatedAt: AT,
      recallId: 'rcl_1',
      replacementVersionId: 'ver_2',
    },
  ],
  screenings: [
    {
      tenantId: 'acme',
      versionId: 'ver_2',
      screened: true,
      note: null,
      residualPii: { EMAIL: 1 },
      summary: 'Goods can be returned within 14 days.',
      keywords: ['returns', 'refund'],
      language: 'en',
      suggestedClassification: 'INTERNAL',
      screenedAt: AT,
    },
  ],
  cleanings: [
    {
      tenantId: 'acme',
      versionId: 'ver_2',
      qualityScore: 60,
      qualityIssues: ['TOO_SHORT'],
      duplicateOf: 'ver_7',
      exactDuplicate: false,
      cleanedAt: AT,
    },
  ],
};

function review(overrides: Partial<ReviewItem>): ReviewItem {
  return {
    id: 'rvt_1',
    kind: 'DOCUMENT_VERSION',
    subjectId: 'ver_2',
    title: 'Returns policy v2',
    spaceIds: ['spc_1'],
    submittedBy: 'steward-2',
    requiredApprovals: 1,
    eligibleRoles: ['steward'],
    details: { documentId: 'doc_1', qualityScore: '60', summary: 'Returns within 14 days.' },
    status: 'OPEN',
    approvedBy: [],
    rejectedBy: null,
    decisions: [],
    requestedAt: AT,
    dueAt: '2026-12-13T09:00:00Z',
    overdue: false,
    myRoles: ['steward'],
    canDecide: true,
    ...overrides,
  };
}

function grant(overrides: Partial<Grant>): Grant {
  return {
    id: 'grt_1',
    agentId: 'support-bot',
    spaceIds: ['spc_1'],
    purposes: ['customer-support'],
    maxLevel: 1,
    anonymization: 'PSEUDONYMIZED',
    allowedModels: [],
    maxChunks: 8,
    expiresAt: '2027-03-01T00:00:00Z',
    status: 'PENDING',
    requestedBy: 'steward-2',
    approvals: [],
    statusReason: null,
    renewalOf: null,
    createdAt: AT,
    updatedAt: AT,
    ...overrides,
  };
}

const source: Source = {
  id: 'src_1',
  tenantId: 'acme',
  spaceId: 'spc_1',
  name: 'Support wiki',
  connection: 'wiki',
  kind: 'CONFLUENCE',
  scope: 'SUPPORT',
  ownerId: 'steward-1',
  intervalMinutes: 60,
  enabled: true,
  nextSyncAt: '2026-12-10T13:00:00Z',
  lastRunAt: AT,
  lastStatus: 'PARTIAL',
  lastError: null,
  createdAt: AT,
};

function run(overrides: Partial<ListedRun>): ListedRun {
  return {
    versionId: 'ver_2',
    tenantId: 'acme',
    documentId: 'doc_1',
    title: 'Returns policy',
    number: 2,
    state: 'STALLED',
    stage: 'IN_REVIEW',
    reviewId: 'rvt_1',
    startedAt: AT,
    updatedAt: AT,
    stalledSince: AT,
    finishedAt: null,
    steps: [],
    ...overrides,
  };
}

const template: NotificationTemplate = {
  templateId: 'ntp_1',
  recallType: 'ERROR',
  version: 1,
  subject: 'Correction for {{recallId}}',
  body: 'An answer you received was wrong: {{reason}}\n\n{{answers}}\n\n{{readLink}}',
  status: 'APPROVED',
  authorId: 'steward-2',
  createdAt: AT,
  approverId: 'steward-1',
  approvedAt: AT,
};

const stats: UsageStats = {
  from: '2026-12-03T12:00:00Z',
  to: '2026-12-10T12:00:00Z',
  byType: { RETRIEVED: 14, CITED: 6, DENIED: 1 },
  agents: [{ agentId: 'support-bot', requests: 9, retrieved: 14, cited: 6 }],
  documents: [{ spaceId: 'spc_1', documentId: 'doc_1', retrieved: 14, cited: 6 }],
};

const entry: AuditEntry = {
  seq: 41,
  eventId: 'evt_41',
  occurredAt: AT,
  recordedAt: AT,
  service: 'grant-service',
  actorType: 'USER',
  actorId: 'steward-2',
  action: 'grant.approved',
  resourceType: 'grant',
  resourceId: 'grt_1',
  decision: 'APPROVED',
  traceId: null,
  attributes: { agentId: 'support-bot' },
  hash: 'c'.repeat(64),
};

const remediation: RemediationRun = {
  runId: 'rmd_1',
  recallId: 'rcl_1',
  status: 'PROPOSED',
  replacementVersionId: 'ver_2',
  spaceIds: ['spc_1'],
  answers: 2,
  changed: 1,
  truncated: false,
  attempts: 1,
  lastError: null,
  decidedBy: null,
  createdAt: AT,
  proposedAt: AT,
  decidedAt: null,
};

const facts: Facts = {
  recallId: 'rcl_1',
  recallType: 'LEAK',
  severity: 'CRITICAL',
  reason: 'Customer list pasted into the FAQ',
  recallStatus: 'CONTAINED',
  openedAt: AT,
  awarenessAt: AT,
  deadline: '2026-12-13T09:00:00Z',
  impactId: 'imp_1',
  impactHash: 'ab'.repeat(32),
  dataSubjects: 12,
  dataCategories: ['EMAIL', 'PERSON'],
  records: 40,
  agents: 2,
  users: 5,
  external: 1,
  answers: 12,
  citedAnswers: 4,
  truncated: false,
  dpoContact: 'dpo@acme.test',
  measures: [{ at: AT, description: 'Knowledge blocked for every agent' }],
};

const breach: ReportView = {
  report: {
    reportId: 'brp_1',
    recallId: 'rcl_1',
    status: 'DRAFT',
    awarenessAt: AT,
    deadline: '2026-12-13T09:00:00Z',
    version: 1,
    risk: null,
    decision: null,
    note: null,
    attempts: 1,
    nextAttemptAt: null,
    createdAt: AT,
    updatedAt: AT,
  },
  hoursLeft: 69,
  current: {
    version: 1,
    facts,
    assessment: null,
    hash: 'd'.repeat(64),
    createdBy: 'system',
    createdAt: AT,
  },
  versions: [{ version: 1, hash: 'd'.repeat(64), risk: null, createdBy: 'system', createdAt: AT }],
  exports: [],
};

/** Answers every page of the console with realistic data. */
export function fillEveryPage(api: FakeApi): void {
  const open = recall();
  api
    .on('GET', '/api/recalls', () => [
      open,
      recall({ recallId: 'rcl_2', type: 'LEAK', severity: 'CRITICAL', status: 'CONTAINED' }),
      recall({ recallId: 'rcl_3', severity: 'LOW', status: 'CLOSED' }),
    ])
    .on('GET', '/api/recalls/rcl_1', () => open)
    .on('GET', '/api/recalls/rcl_1/impact', () => impact())
    .on('GET', '/api/recalls/rcl_1/impact/exposures', () => exposures(3))
    .on('GET', '/api/recalls/rcl_1/revocations', () => [])
    .on('GET', '/api/recalls/rcl_1/notifications', () => [])
    .on('GET', '/api/steward/remediations', () => [remediation])
    .on('GET', '/api/steward/remediations/rmd_1', () => ({
      run: remediation,
      items: [
        {
          answerId: 'ans_1',
          outcome: 'CHANGED',
          note: null,
          question: 'How long can I return goods?',
          original: 'You have 30 days.',
          corrected: 'You have 14 days.',
          excluded: false,
        },
        {
          answerId: 'ans_2',
          outcome: 'UNCHANGED',
          note: null,
          question: 'Who pays for the return?',
          original: 'The customer.',
          corrected: 'The customer.',
          excluded: false,
        },
      ],
    }))
    .on('GET', '/api/reviews', () => [
      review({}),
      review({ id: 'rvt_2', submittedBy: 'steward-1', canDecide: false, overdue: true }),
    ])
    .on('GET', '/api/grants', () => [grant({}), grant({ id: 'grt_2', requestedBy: 'steward-1' })])
    .on('GET', '/api/spaces', () => [space, { ...space, id: 'spc_2', name: 'HR', frozen: true }])
    .on('GET', '/api/spaces/spc_1', () => space)
    .on('GET', '/api/spaces/spc_1/documents', () => [document.document])
    .on('GET', '/api/documents/doc_1', () => document)
    .on('GET', '/api/connectors', () => [source])
    .on('GET', '/api/connectors/connections', (): Connection[] => [
      { name: 'wiki', kind: 'CONFLUENCE' },
    ])
    .on('GET', '/api/pipeline/runs', () => [
      run({}),
      run({ versionId: 'ver_3', title: 'Travel expenses', number: 1 }),
    ])
    .on('GET', '/api/breach-reports', () => [breach])
    .on('GET', '/api/breach-reports/brp_1', () => breach)
    .on('GET', '/api/notification-templates', () => [template])
    .on('GET', '/api/trace/stats', () => stats)
    .on('GET', '/api/audit/events', () => ({ entries: [entry], nextBeforeSeq: null }));
}
