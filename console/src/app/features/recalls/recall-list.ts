import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Recall, RecallApi, RecallStatus } from '../../core/api/recalls';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge, statusLabel } from '../../shared/status-badge';
import { RECALL_STEPS } from './recall-rules';
import { LabelPipe } from '../../shared/label';

@Component({
  selector: 'rc-recall-list',
  imports: [RouterLink, FormsModule, DatePipe, StatusBadge, ErrorAlert, LabelPipe],
  template: `
    <div class="d-flex justify-content-between align-items-center gap-3 mb-3">
      <h1 class="page-title mb-0 me-auto">Recalls</h1>
      <label class="visually-hidden" for="status">Status</label>
      <select
        id="status"
        class="form-select w-auto"
        [ngModel]="status()"
        (ngModelChange)="filter($event)"
      >
        <option [ngValue]="null">All statuses</option>
        @for (s of statuses; track s) {
          <option [ngValue]="s">{{ label(s) }}</option>
        }
      </select>
      <a class="btn btn-primary" routerLink="/recalls/new">New recall</a>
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
              <td>{{ r.type | label }}</td>
              <td><rc-status [value]="r.severity" /></td>
              <td><rc-status [value]="r.status" /></td>
              <td class="text-truncate" style="max-width: 20rem" [title]="r.reason">
                {{ r.reason }}
              </td>
              <td class="text-nowrap">{{ r.openedAt | date: 'd MMM y, HH:mm' }}</td>
            </tr>
          } @empty {
            @if (!error()) {
              <tr>
                <td colspan="6" class="text-center text-secondary py-4">
                  {{ loading() ? 'Loading...' : 'No recalls' }}
                </td>
              </tr>
            }
          }
        </tbody>
      </table>
    </div>
  `,
})
export class RecallList {
  protected readonly label = statusLabel;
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
