import { Component, computed, input } from '@angular/core';

export type Tone = 'ok' | 'info' | 'accent' | 'warn' | 'orange' | 'bad' | 'neutral';

const TONES: Record<string, Tone> = {
  ACTIVE: 'ok',
  ACCEPTED: 'ok',
  ACKED: 'ok',
  CLOSED: 'ok',
  DECIDED: 'ok',
  PUBLISHED: 'ok',
  READ: 'ok',
  SUCCEEDED: 'ok',
  UNCHANGED: 'ok',
  NOTHING_TO_CORRECT: 'ok',
  INDEXED: 'ok',
  DELIVERED: 'ok',
  ASSESSED: 'info',
  MONITORING: 'info',
  IN_REVIEW: 'info',
  QUEUED: 'info',
  EXPORTED: 'info',
  RUNNING: 'info',
  UPLOADED: 'info',
  EXTRACTED: 'info',
  CLEANED: 'info',
  PII_PROCESSED: 'info',
  RETRIEVED: 'info',
  APPROVED: 'accent',
  CONTAINED: 'accent',
  SENT: 'accent',
  CITED: 'accent',
  NOTIFYING: 'warn',
  PENDING: 'warn',
  PAUSED: 'warn',
  OPEN: 'warn',
  ISSUED: 'warn',
  PARTIAL: 'warn',
  PROPOSED: 'warn',
  CHANGED: 'warn',
  MEDIUM: 'warn',
  PROPAGATED: 'warn',
  HIGH: 'orange',
  SUSPENDED: 'bad',
  FROZEN: 'bad',
  REJECTED: 'bad',
  RECALLED: 'bad',
  OVERDUE: 'bad',
  FAILED: 'bad',
  STALLED: 'bad',
  CRITICAL: 'bad',
  REFUSED: 'bad',
  OPENED: 'neutral',
  CANCELLED: 'neutral',
  REVOKED: 'neutral',
  EXPIRED: 'neutral',
  WITHDRAWN: 'neutral',
  DRAFT: 'neutral',
  NOT_APPLICABLE: 'neutral',
  ABANDONED: 'neutral',
  LOW: 'neutral',
  SKIPPED: 'neutral',
  NO_REPLACEMENT: 'neutral',
  NO_CONTENT: 'neutral',
  DENIED: 'neutral',
  RETIRED: 'neutral',
};

/** Coloured status chip; every status has the same size so tables line up. */
@Component({
  selector: 'rc-status',
  template: `<span class="status" [class]="'tone-' + tone()">{{ label() }}</span>`,
})
export class StatusBadge {
  readonly value = input.required<string>();
  protected readonly tone = computed(() => toneOf(this.value()));
  protected readonly label = computed(() => statusLabel(this.value()));
}

export function toneOf(value: string): Tone {
  return TONES[value] ?? 'neutral';
}

export function statusLabel(value: string): string {
  const words = value.replaceAll('_', ' ').toLowerCase();
  return words.charAt(0).toUpperCase() + words.slice(1);
}
