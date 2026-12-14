import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { CLASSIFICATIONS } from '../../core/api/catalog';
import {
  REVIEW_STATUSES,
  ReviewDecision,
  ReviewItem,
  ReviewStatus,
  ReviewsApi,
} from '../../core/api/reviews';
import { AuthService } from '../../core/auth';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';

const KIND_LABELS: Record<string, string> = {
  DOCUMENT_VERSION: 'Document',
  GRANT: 'Grant',
  RECALL: 'Recall',
  REMEDIATION: 'Remediation',
};

@Component({
  selector: 'rc-review-queue',
  imports: [DatePipe, FormsModule, RouterLink, ErrorAlert, StatusBadge],
  template: `
    <div class="d-flex align-items-center justify-content-between mb-3">
      <h1 class="page-title mb-0">Review queue</h1>
      <div>
        <label class="visually-hidden" for="review-status">Status</label>
        <select
          id="review-status"
          class="form-select form-select-sm"
          [ngModel]="status()"
          (ngModelChange)="show($event)"
        >
          @for (s of statuses; track s) {
            <option [value]="s">{{ s.toLowerCase() }}</option>
          }
        </select>
      </div>
    </div>
    <rc-error [message]="error()" />
    <div class="card">
      <table class="table mb-0">
        <thead>
          <tr>
            <th scope="col">Item</th>
            <th scope="col">Submitted by</th>
            <th scope="col">Approvals</th>
            <th scope="col">Due</th>
            <th scope="col" style="width: 40%">Decision</th>
          </tr>
        </thead>
        <tbody>
          @for (r of items(); track r.id) {
            <tr>
              <td>
                <span class="badge text-bg-light border me-1">{{ kind(r) }}</span>
                <a [routerLink]="link(r)">{{ r.title }}</a>
                <div class="small text-secondary mono">{{ r.spaceIds.join(', ') }}</div>
                @if (r.details['screened'] === 'false') {
                  <span class="badge text-bg-warning me-1">Not fully screened</span>
                }
                @if (r.details['residualPii'] && r.details['residualPii'] !== '0') {
                  <span class="badge text-bg-danger me-1"
                    >Residual PII: {{ r.details['residualPii'] }}</span
                  >
                }
                @if (r.details['qualityScore']; as q) {
                  <span
                    class="badge me-1"
                    [class.text-bg-warning]="!!r.details['qualityIssues']"
                    [class.text-bg-light]="!r.details['qualityIssues']"
                    [class.border]="!r.details['qualityIssues']"
                    [title]="r.details['qualityIssues'] ?? ''"
                    >Quality {{ q }}</span
                  >
                }
                @if (r.details['duplicateOf']; as dup) {
                  <span class="badge text-bg-danger me-1" [title]="dup">{{
                    r.details['exactDuplicate'] === 'true' ? 'Duplicate' : 'Near duplicate'
                  }}</span>
                }
                @if (r.details['suggestedClassification']; as c) {
                  <span class="badge text-bg-light border me-1"
                    >Suggested: {{ c.toLowerCase() }}</span
                  >
                }
                @if (r.details['summary']; as s) {
                  <div class="small">{{ s }}</div>
                }
              </td>
              <td class="mono small" [title]="r.submittedBy">{{ who(r.submittedBy) }}</td>
              <td>
                {{ r.approvedBy.length }} / {{ r.requiredApprovals }}
                <div class="small text-secondary">
                  {{ r.eligibleRoles.join(', ').toLowerCase() }}
                </div>
              </td>
              <td class="text-nowrap" [class.text-danger]="r.overdue">
                {{ r.dueAt ? (r.dueAt | date: 'yyyy-MM-dd HH:mm') : '-' }}
              </td>
              <td>
                @if (r.canDecide) {
                  <div class="input-group input-group-sm">
                    <label class="visually-hidden" [for]="'note-' + r.id">Comment or reason</label>
                    <input
                      [id]="'note-' + r.id"
                      class="form-control"
                      placeholder="Comment or reason"
                      [(ngModel)]="notes[r.id]"
                    />
                    @if (r.kind === 'DOCUMENT_VERSION') {
                      <label class="visually-hidden" [for]="'class-' + r.id">Classification</label>
                      <select
                        [id]="'class-' + r.id"
                        class="form-select"
                        style="max-width: 9rem"
                        [ngModel]="levels[r.id] ?? null"
                        (ngModelChange)="levels[r.id] = $event"
                      >
                        <option [ngValue]="null">
                          {{ r.details['classification']?.toLowerCase() }}
                        </option>
                        @for (c of classifications; track c; let level = $index) {
                          <option [ngValue]="level">{{ c.toLowerCase() }}</option>
                        }
                      </select>
                    }
                    <button
                      type="button"
                      class="btn btn-primary"
                      [disabled]="busy()"
                      (click)="approve(r)"
                    >
                      Approve
                    </button>
                    <button
                      type="button"
                      class="btn btn-outline-danger"
                      [disabled]="busy() || !notes[r.id]"
                      (click)="reject(r)"
                    >
                      Reject
                    </button>
                  </div>
                } @else {
                  <rc-status [value]="r.status" />
                  <span class="small text-secondary ms-1">{{ note(r) }}</span>
                }
                @if (refused(r); as d) {
                  <div class="small text-danger mt-1">
                    {{ d.reviewerId }}: {{ d.refusedReason }}
                  </div>
                }
              </td>
            </tr>
          } @empty {
            <tr>
              <td colspan="5" class="text-center text-secondary py-4">Nothing to review</td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class ReviewQueue {
  private readonly api = inject(ReviewsApi);
  private readonly auth = inject(AuthService);

  protected readonly statuses = REVIEW_STATUSES;
  protected readonly classifications = CLASSIFICATIONS;
  protected readonly status = signal<ReviewStatus>('OPEN');
  protected readonly items = signal<ReviewItem[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly notes: Record<string, string> = {};
  protected readonly levels: Record<string, number | null> = {};

  constructor() {
    this.load();
  }

  protected show(status: ReviewStatus): void {
    this.status.set(status);
    this.load();
  }

  protected kind(r: ReviewItem): string {
    return KIND_LABELS[r.kind] ?? r.kind;
  }

  protected link(r: ReviewItem): string[] {
    switch (r.kind) {
      case 'DOCUMENT_VERSION':
        return ['/documents', r.details['documentId']];
      case 'RECALL':
        return ['/recalls', r.subjectId];
      case 'REMEDIATION':
        return ['/remediations', r.subjectId];
      default:
        return ['/grants'];
    }
  }

  protected who(userId: string): string {
    return userId === this.auth.userId() ? 'you' : userId.slice(0, 8);
  }

  /** Why the caller cannot decide on an open item; nothing for a closed one. */
  protected note(r: ReviewItem): string {
    if (r.status !== 'OPEN') {
      return '';
    }
    const me = this.auth.userId();
    if (r.submittedBy === me) {
      return 'submitted by you';
    }
    if (r.decisions.some((d) => d.reviewerId === me && d.state === 'PENDING')) {
      return 'your decision is being applied';
    }
    return r.myRoles.length === 0 ? 'you hold none of the roles' : 'you have decided';
  }

  protected refused(r: ReviewItem): ReviewDecision | undefined {
    return [...r.decisions].reverse().find((d) => d.state === 'REFUSED');
  }

  protected approve(r: ReviewItem): void {
    this.decide(
      this.api.approve(r.id, this.notes[r.id]?.trim() || null, this.levels[r.id] ?? null),
    );
  }

  protected reject(r: ReviewItem): void {
    this.decide(this.api.reject(r.id, this.notes[r.id].trim()));
  }

  private decide(call: Observable<ReviewItem>): void {
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.load();
      },
      error: (e) => {
        this.error.set(problemMessage(e));
        this.busy.set(false);
      },
    });
  }

  private load(): void {
    this.api.list(this.status()).subscribe({
      next: (items) => {
        this.items.set(items);
        this.error.set(null);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
