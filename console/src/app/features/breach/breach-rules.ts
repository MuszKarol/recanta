import { BreachDecision, BreachRisk, BreachReport } from '../../core/api/breach-reports';

export type DeadlineState = 'none' | 'open' | 'urgent' | 'overdue' | 'decided';

/** Art. 33(1): a breach that is a risk to people must be notified, so only NONE allows silence. */
export function allowedDecisions(risk: BreachRisk | null | undefined): BreachDecision[] {
  return risk === 'NONE' ? ['NOTIFY', 'NO_NOTIFICATION'] : risk ? ['NOTIFY'] : [];
}

export function deadlineState(report: BreachReport, now: Date): DeadlineState {
  if (report.status === 'DECIDED') {
    return 'decided';
  }
  if (!report.deadline) {
    return 'none';
  }
  const left = Date.parse(report.deadline) - now.getTime();
  if (left < 0) {
    return 'overdue';
  }
  return left <= 24 * 3_600_000 ? 'urgent' : 'open';
}

/** Hours to the 72-hour deadline, rounded down; negative once it has passed. */
export function hoursLeft(report: BreachReport, now: Date): number | null {
  return report.deadline
    ? Math.floor((Date.parse(report.deadline) - now.getTime()) / 3_600_000)
    : null;
}

/** A late notification must explain the delay (Art. 33(1)). */
export function needsDelayReason(report: BreachReport, now: Date): boolean {
  return deadlineState(report, now) === 'overdue';
}
