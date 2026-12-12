import { Component, computed, input } from '@angular/core';

const TONES: Record<string, string> = {
  OPENED: 'secondary',
  ASSESSED: 'info',
  APPROVED: 'primary',
  CONTAINED: 'primary',
  NOTIFYING: 'warning',
  MONITORING: 'warning',
  CLOSED: 'success',
  CANCELLED: 'secondary',
  ACTIVE: 'success',
  PENDING: 'warning',
  SUSPENDED: 'danger',
  REVOKED: 'secondary',
  EXPIRED: 'secondary',
  OPEN: 'warning',
  REJECTED: 'danger',
  PUBLISHED: 'success',
  RECALLED: 'danger',
  WITHDRAWN: 'secondary',
  ISSUED: 'warning',
  OVERDUE: 'danger',
  ACKED: 'success',
  DRAFT: 'secondary',
  DECIDED: 'success',
  NOT_APPLICABLE: 'light',
  QUEUED: 'info',
  SENT: 'primary',
  READ: 'success',
  EXPORTED: 'info',
  FAILED: 'danger',
  SUCCEEDED: 'success',
  RUNNING: 'info',
  STALLED: 'danger',
  ABANDONED: 'secondary',
  PARTIAL: 'warning',
  LOW: 'secondary',
  MEDIUM: 'info',
  HIGH: 'warning',
  CRITICAL: 'danger',
  PROPOSED: 'warning',
  NOTHING_TO_CORRECT: 'success',
  SKIPPED: 'secondary',
  CHANGED: 'warning',
  UNCHANGED: 'success',
  NO_REPLACEMENT: 'secondary',
  NO_CONTENT: 'light',
  DENIED: 'secondary',
};

@Component({
  selector: 'rc-status',
  template: `<span class="badge" [class]="'text-bg-' + tone()">{{ label() }}</span>`,
})
export class StatusBadge {
  readonly value = input.required<string>();
  protected readonly tone = computed(() => TONES[this.value()] ?? 'light');
  protected readonly label = computed(() => this.value().replaceAll('_', ' ').toLowerCase());
}
