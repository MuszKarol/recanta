import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import { CatalogApi, ReviewTask } from '../../core/api/catalog';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';

@Component({
  selector: 'rc-review-queue',
  imports: [DatePipe, FormsModule, RouterLink, ErrorAlert],
  template: `
    <h1 class="page-title">Review queue</h1>
    <rc-error [message]="error()" />
    <div class="card">
      <table class="table mb-0">
        <thead>
          <tr>
            <th scope="col">Document</th>
            <th scope="col">Submitted by</th>
            <th scope="col">Approvals</th>
            <th scope="col">Due</th>
            <th scope="col" style="width: 40%">Decision</th>
          </tr>
        </thead>
        <tbody>
          @for (t of tasks(); track t.id) {
            <tr>
              <td>
                <a class="mono" [routerLink]="['/documents', t.documentId]">{{ t.documentId }}</a>
                <div class="small text-secondary mono">{{ t.versionId }}</div>
              </td>
              <td>{{ t.submittedBy }}</td>
              <td>{{ approvals(t) }} / {{ t.requiredApprovals }}</td>
              <td [class.text-danger]="overdue(t)">{{ t.dueAt | date: 'yyyy-MM-dd HH:mm' }}</td>
              <td>
                <div class="input-group input-group-sm">
                  <label class="visually-hidden" [for]="'note-' + t.id">Comment or reason</label>
                  <input
                    [id]="'note-' + t.id"
                    class="form-control"
                    placeholder="Comment or reason"
                    [(ngModel)]="notes[t.id]"
                  />
                  <button
                    type="button"
                    class="btn btn-primary"
                    [disabled]="busy()"
                    (click)="approve(t)"
                  >
                    Approve
                  </button>
                  <button
                    type="button"
                    class="btn btn-outline-danger"
                    [disabled]="busy() || !notes[t.id]"
                    (click)="reject(t)"
                  >
                    Reject
                  </button>
                </div>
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
  private readonly api = inject(CatalogApi);

  protected readonly tasks = signal<ReviewTask[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly notes: Record<string, string> = {};

  constructor() {
    this.load();
  }

  protected approvals(task: ReviewTask): number {
    return task.decisions.filter((d) => d.approved).length;
  }

  protected overdue(task: ReviewTask): boolean {
    return new Date(task.dueAt).getTime() < Date.now();
  }

  protected approve(task: ReviewTask): void {
    this.decide(this.api.approveReview(task.id, this.notes[task.id]?.trim() || null));
  }

  protected reject(task: ReviewTask): void {
    this.decide(this.api.rejectReview(task.id, this.notes[task.id].trim()));
  }

  private decide(call: Observable<ReviewTask>): void {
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
    this.api.reviews().subscribe({
      next: (tasks) => {
        this.tasks.set(tasks);
        this.error.set(null);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
