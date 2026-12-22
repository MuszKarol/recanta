import { PipelineRun, StageReached } from '../../core/api/pipeline';
import { statusLabel } from '../../shared/status-badge';

export function duration(ms: number): string {
  const s = Math.max(0, Math.round(ms / 1000));
  if (s < 60) {
    return `${s} s`;
  }
  const min = Math.round(s / 60);
  if (min < 60) {
    return `${min} min`;
  }
  const h = Math.round(min / 60);
  return h < 48 ? `${h} h` : `${Math.round(h / 24)} d`;
}

/** Each step with the time it took since the previous one. */
export function timeline(steps: StageReached[]): { step: StageReached; took: string | null }[] {
  return steps.map((step, i) => ({
    step,
    took: i === 0 ? null : duration(Date.parse(step.at) - Date.parse(steps[i - 1].at)),
  }));
}

/** How long an open run has been waiting at its current stage. */
export function waiting(run: PipelineRun, now: Date): string | null {
  if (run.finishedAt) {
    return null;
  }
  const since = run.stalledSince ?? run.steps.at(-1)?.at ?? run.updatedAt;
  return duration(now.getTime() - Date.parse(since));
}

export function stageLabel(stage: string): string {
  return stage === 'PII_PROCESSED' ? 'PII' : statusLabel(stage);
}
