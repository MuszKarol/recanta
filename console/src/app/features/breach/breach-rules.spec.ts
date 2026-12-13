import { BreachReport } from '../../core/api/breach-reports';
import { allowedDecisions, deadlineState, hoursLeft, needsDelayReason } from './breach-rules';

const NOW = new Date('2026-12-11T12:00:00Z');

function report(status: BreachReport['status'], deadline: string | null): BreachReport {
  return {
    reportId: 'brp_1',
    recallId: 'rcl_1',
    status,
    awarenessAt: '2026-12-10T12:00:00Z',
    deadline,
    version: 1,
    risk: null,
    decision: null,
    note: null,
    attempts: 0,
    nextAttemptAt: null,
    createdAt: '2026-12-10T12:00:00Z',
    updatedAt: '2026-12-10T12:00:00Z',
  };
}

describe('breach rules', () => {
  it('allows silence only for a breach without risk', () => {
    expect(allowedDecisions('NONE')).toEqual(['NOTIFY', 'NO_NOTIFICATION']);
    expect(allowedDecisions('RISK')).toEqual(['NOTIFY']);
    expect(allowedDecisions('HIGH')).toEqual(['NOTIFY']);
    expect(allowedDecisions(null)).toEqual([]);
  });

  it('turns urgent in the last day and overdue after the deadline', () => {
    expect(deadlineState(report('DRAFT', '2026-12-13T12:00:00Z'), NOW)).toBe('open');
    expect(deadlineState(report('DRAFT', '2026-12-12T06:00:00Z'), NOW)).toBe('urgent');
    expect(deadlineState(report('DRAFT', '2026-12-11T11:00:00Z'), NOW)).toBe('overdue');
    expect(deadlineState(report('DECIDED', '2026-12-11T11:00:00Z'), NOW)).toBe('decided');
    expect(deadlineState(report('PENDING', null), NOW)).toBe('none');
  });

  it('counts whole hours and asks for a delay reason once late', () => {
    expect(hoursLeft(report('DRAFT', '2026-12-12T06:30:00Z'), NOW)).toBe(18);
    expect(hoursLeft(report('DRAFT', '2026-12-11T10:30:00Z'), NOW)).toBe(-2);
    expect(needsDelayReason(report('DRAFT', '2026-12-11T11:00:00Z'), NOW)).toBe(true);
    expect(needsDelayReason(report('DRAFT', '2026-12-12T11:00:00Z'), NOW)).toBe(false);
  });
});
