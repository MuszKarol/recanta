import { Source, SyncRun } from '../../core/api/connectors';
import { intervalLabel, runSummary, scopeValid, stoppedBySystem } from './connector-rules';

function run(changes: Partial<SyncRun>): SyncRun {
  return {
    id: 'run_1',
    sourceId: 'src_1',
    startedAt: '2026-12-12T08:00:00Z',
    finishedAt: '2026-12-12T08:00:05Z',
    status: 'SUCCEEDED',
    created: 0,
    updated: 0,
    unchanged: 0,
    skipped: 0,
    removed: 0,
    failed: 0,
    truncated: false,
    error: null,
    failures: [],
    ...changes,
  };
}

describe('connector rules', () => {
  it('checks scopes like the server', () => {
    expect(scopeValid('S3', '')).toBe(true);
    expect(scopeValid('S3', 'policies/hr/')).toBe(true);
    expect(scopeValid('S3', '/abs')).toBe(false);
    expect(scopeValid('S3', 'a/../b')).toBe(false);
    expect(scopeValid('CONFLUENCE', 'HR')).toBe(true);
    expect(scopeValid('CONFLUENCE', '~jdoe')).toBe(true);
    expect(scopeValid('CONFLUENCE', '')).toBe(false);
    expect(scopeValid('CONFLUENCE', 'H R')).toBe(false);
  });

  it('labels intervals', () => {
    expect(intervalLabel(15)).toBe('15 min');
    expect(intervalLabel(120)).toBe('2 h');
    expect(intervalLabel(1440)).toBe('1 d');
  });

  it('summarizes runs', () => {
    expect(runSummary(run({ created: 2, updated: 1, failed: 1 }))).toBe(
      '2 new, 1 changed, 1 failed',
    );
    expect(runSummary(run({ unchanged: 4 }))).toBe('no changes');
    expect(runSummary(run({}))).toBe('nothing found');
    expect(runSummary(run({ created: 3, truncated: true }))).toBe('3 new, more left');
  });

  it('tells sources stopped by the system from paused ones', () => {
    const base = { enabled: false, lastError: null } as Source;
    expect(stoppedBySystem(base)).toBe(false);
    expect(stoppedBySystem({ ...base, lastError: 'Owner left' })).toBe(true);
    expect(stoppedBySystem({ ...base, enabled: true, lastError: 'Listing failed' })).toBe(false);
  });
});
