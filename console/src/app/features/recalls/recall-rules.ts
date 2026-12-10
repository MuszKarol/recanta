import { ApprovalRole, Recall, RecallStatus, Severity } from '../../core/api/recalls';

export const RECALL_STEPS: RecallStatus[] = [
  'OPENED',
  'ASSESSED',
  'APPROVED',
  'CONTAINED',
  'NOTIFYING',
  'MONITORING',
  'CLOSED',
];

const BREACH_HOURS = 72;

export function requiredRoles(severity: Severity): ApprovalRole[] {
  switch (severity) {
    case 'LOW':
    case 'MEDIUM':
      return ['STEWARD'];
    case 'HIGH':
      return ['STEWARD', 'SPACE_OWNER'];
    case 'CRITICAL':
      return ['STEWARD', 'DPO'];
  }
}

export function missingRoles(recall: Recall): ApprovalRole[] {
  const given = new Set(recall.approvals.map((a) => a.role));
  return requiredRoles(recall.severity).filter((role) => !given.has(role));
}

export function isFinal(status: RecallStatus): boolean {
  return status === 'CLOSED' || status === 'CANCELLED';
}

/** Index in the progress bar; a cancelled recall stops where it was cancelled. */
export function stepIndex(status: RecallStatus): number {
  return status === 'CANCELLED' ? 1 : RECALL_STEPS.indexOf(status);
}

export interface RecallActions {
  approve: boolean;
  cancel: boolean;
  approveNotifications: boolean;
  close: boolean;
}

/** What the current user may try; the server still decides on roles. */
export function availableActions(recall: Recall, userId: string | null): RecallActions {
  const approvedByMe = recall.approvals.some((a) => a.actorId === userId);
  return {
    approve: recall.status === 'ASSESSED' && recall.openedBy !== userId && !approvedByMe,
    cancel: recall.status === 'OPENED' || recall.status === 'ASSESSED',
    approveNotifications: recall.status === 'NOTIFYING' && recall.notificationsApprovedBy === null,
    close: recall.status === 'NOTIFYING' || recall.status === 'MONITORING',
  };
}

/** GDPR Art. 33 deadline for leaks; null for other recall types. */
export function breachDeadline(recall: Recall): Date | null {
  if (recall.type !== 'LEAK') {
    return null;
  }
  return new Date(new Date(recall.awarenessAt).getTime() + BREACH_HOURS * 3_600_000);
}

export function hoursLeft(deadline: Date, now: Date): number {
  return Math.max(0, Math.floor((deadline.getTime() - now.getTime()) / 3_600_000));
}

/** Splits free text into ids: commas, spaces and new lines all separate. */
export function parseIds(text: string): string[] {
  return [
    ...new Set(
      text
        .split(/[\s,;]+/)
        .map((id) => id.trim())
        .filter((id) => id.length > 0),
    ),
  ];
}
