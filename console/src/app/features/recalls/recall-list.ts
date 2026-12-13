import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Recall, RecallApi, RecallStatus } from '../../core/api/recalls';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';
import { RECALL_STEPS } from './recall-rules';

@Component({
  selector: 'rc-recall-list',
  imports: [RouterLink, FormsModule, DatePipe, StatusBadge, ErrorAlert],
  template: `
    <div class="d-flex justify-content-between align-items-center mb-3">
      <h1 class="page-title mb-0">Recalls</h1>
      <a class="btn btn-primary" routerLink="/recalls/new">New recall</a>
    </div>
    <div class="mb-3" style="max-width: 16rem">
      <label class="form-label small text-secondary" for="status">Status</label>
      <select
        id="status"
        class="form-select form-select-sm"
        [ngModel]="status()"
        (ngModelChange)="filter($event)"
      >
        <option [ngValue]="null">All</option>
        @for (s of statuses; track s) {
          <option [ngValue]="s">{{ s.toLowerCase() }}</option>
        }
      </select>
    </div>
    <rc-error [message]="error()" />
    <div class="card">
      <table class="table table-hover mb-0">
        <thead>
          <tr>
            <th scope="col">Recall</th>
            <th scope="col">Type</th>
            <th scope="col">Severity</th>
            <th scope="col">Status</th>
            <th scope="col">Reason</th>
            <th scope="col">Opened</th>
          </tr>
        </thead>
        <tbody>
          @for (r of recalls(); track r.recallId) {
            <tr>
              <td>
                <a class="mono" [routerLink]="['/recalls', r.recallId]">{{ r.recallId }}</a>
              </td>
              <td>{{ r.type.toLowerCase() }}</td>
              <td><rc-status [value]="r.severity" /></td>
              <td><rc-status [value]="r.status" /></td>
              <td class="text-truncate" style="max-width: 24rem">{{ r.reason }}</td>
              <td>{{ r.openedAt | date: 'yyyy-MM-dd HH:mm' }}</td>
            </tr>
          } @empty {
            <tr>
              <td colspan="6" class="text-center text-secondary py-4">
                {{ loading() ? 'Loading...' : 'No recalls' }}
              </td>
            </tr>
          }
        </tbody>
      </table>
    </div>
  `,
})
export class RecallList {
  private readonly api = inject(RecallApi);

  protected readonly statuses: RecallStatus[] = [...RECALL_STEPS, 'CANCELLED'];
  protected readonly status = signal<RecallStatus | null>(null);
  protected readonly recalls = signal<Recall[]>([]);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);

  constructor() {
    this.load();
  }

  protected filter(status: RecallStatus | null): void {
    this.status.set(status);
    this.load();
  }

  private load(): void {
    this.loading.set(true);
    this.api.list(this.status()).subscribe({
      next: (recalls) => {
        this.recalls.set(recalls);
        this.error.set(null);
        this.loading.set(false);
      },
      error: (e) => {
        this.error.set(problemMessage(e));
        this.loading.set(false);
      },
    });
  }
}
