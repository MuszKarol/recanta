import { PipelineRun } from '../../core/api/pipeline';
import { duration, stageLabel, timeline, waiting } from './pipeline-rules';

describe('pipeline rules', () => {
  it('formats durations', () => {
    expect(duration(400)).toBe('0 s');
    expect(duration(42_000)).toBe('42 s');
    expect(duration(5 * 60_000)).toBe('5 min');
    expect(duration(3 * 3_600_000)).toBe('3 h');
    expect(duration(72 * 3_600_000)).toBe('3 d');
  });

  it('measures each step from the previous one', () => {
    const steps = timeline([
      { stage: 'UPLOADED', at: '2026-12-12T09:00:00Z', detail: null },
      { stage: 'EXTRACTED', at: '2026-12-12T09:00:03Z', detail: '96 characters' },
      { stage: 'CLEANED', at: '2026-12-12T09:10:03Z', detail: null },
    ]);
    expect(steps.map((s) => s.took)).toEqual([null, '3 s', '10 min']);
  });

  it('tells how long an open run waits', () => {
    const run = {
      finishedAt: null,
      stalledSince: null,
      updatedAt: '2026-12-12T09:00:00Z',
      steps: [{ stage: 'IN_REVIEW', at: '2026-12-12T08:00:00Z', detail: null }],
    } as unknown as PipelineRun;
    const now = new Date('2026-12-12T11:00:00Z');
    expect(waiting(run, now)).toBe('3 h');
    expect(waiting({ ...run, stalledSince: '2026-12-12T10:30:00Z' }, now)).toBe('30 min');
    expect(waiting({ ...run, finishedAt: '2026-12-12T10:00:00Z' }, now)).toBeNull();
  });

  it('labels stages', () => {
    expect(stageLabel('PII_PROCESSED')).toBe('PII');
    expect(stageLabel('IN_REVIEW')).toBe('in review');
  });
});
