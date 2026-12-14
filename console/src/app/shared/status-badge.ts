import { Component, computed, input } from '@angular/core';

const TONES: Record<string, string> = {
  OPENED: 'neutral',
  ASSESSED: 'info',
  APPROVED: 'accent',
  CONTAINED: 'accent',
  NOTIFYING: 'warn',
  MONITORING: 'warn',
  CLOSED: 'ok',
  CANCELLED: 'neutral',
  ACTIVE: 'ok',
  PENDING: 'warn',
  SUSPENDED: 'bad',
  REVOKED: 'neutral',
  EXPIRED: 'neutral',
  OPEN: 'warn',
  REJECTED: 'bad',
  PUBLISHED: 'ok',
  RECALLED: 'bad',
  WITHDRAWN: 'neutral',
  ISSUED: 'warn',
  OVERDUE: 'bad',
  ACKED: 'ok',
  DRAFT: 'neutral',
  DECIDED: 'ok',
  NOT_APPLICABLE: 'neutral',
  QUEUED: 'info',
  SENT: 'accent',
  READ: 'ok',
  EXPORTED: 'info',
  FAILED: 'bad',
  SUCCEEDED: 'ok',
  RUNNING: 'info',
  STALLED: 'bad',
  ABANDONED: 'neutral',
  PARTIAL: 'warn',
  LOW: 'neutral',
  MEDIUM: 'info',
  HIGH: 'warn',
  CRITICAL: 'bad',
  PROPOSED: 'warn',
  NOTHING_TO_CORRECT: 'ok',
  SKIPPED: 'neutral',
  CHANGED: 'warn',
  UNCHANGED: 'ok',
  NO_REPLACEMENT: 'neutral',
  NO_CONTENT: 'neutral',
  DENIED: 'neutral',
};

@Component({
  selector: 'rc-status',
  template: `<span class="pill dot" [class]="'pill-' + tone()">{{ label() }}</span>`,
})
export class StatusBadge {
  readonly value = input.required<string>();
  protected readonly tone = computed(() => TONES[this.value()] ?? 'neutral');
  protected readonly label = computed(() => statusLabel(this.value()));
}

export function statusLabel(value: string): string {
  const words = value.replaceAll('_', ' ').toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
}
