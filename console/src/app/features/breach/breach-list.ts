import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  BreachReportApi,
  REPORT_STATUSES,
  ReportStatus,
  ReportView,
} from '../../core/api/breach-reports';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';
import { DeadlineState, deadlineState, hoursLeft } from './breach-rules';
import { LabelPipe } from '../../shared/label';

@Component({
  selector: 'rc-breach-list',
  imports: [DatePipe, FormsModule, RouterLink, ErrorAlert, StatusBadge, LabelPipe],
  template: `
    <div class="d-flex align-items-center justify-content-between mb-3">
      <h1 class="page-title mb-0">Breach reports</h1>
      <div>
        <label class="visually-hidden" for="breach-status">Status</label>
        <select
          id="breach-status"
          class="form-select"
          [ngModel]="status()"
          (ngModelChange)="show($event)"
        >
          @for (s of statuses; track s) {
            <option [value]="s">{{ s | label }}</option>
          }
          <option value="">All statuses</option>
        </select>
      </div>
    </div>
    <rc-error [message]="error()" />
    <div class="card">
      <table class="table mb-0">
        <thead>
          <tr>
            <th scope="col">Recall</th>
            <th scope="col">Status</th>
            <th scope="col">Risk</th>
            <th scope="col">Deadline (72 h)</th>
            <th scope="col">Decision</th>
          </tr>
        </thead>
        <tbody>
          @for (v of reports(); track v.report.reportId) {
            <tr>
              <td>
                <a [routerLink]="['/breach-reports', v.report.reportId]" class="mono">
                  {{ v.report.recallId }}
                </a>
                <div class="small text-secondary">v{{ v.report.version }}</div>
              </td>
              <td><rc-status [value]="v.report.status" /></td>
              <td>{{ v.report.risk | label }}</td>
              <td class="text-nowrap" [class]="tone(state(v))">
                {{ v.report.deadline ? (v.report.deadline | date: 'd MMM y, HH:mm') : '-' }}
                @switch (state(v)) {
                  @case ('overdue') {
                    <div class="small">overdue</div>
                  }
                  @case ('urgent') {
                    <div class="small">{{ left(v) }} h left</div>
                  }
                  @case ('open') {
                    <div class="small text-secondary">{{ left(v) }} h left</div>
                  }
                }
              </td>
              <td>
                @if (v.report.decision; as d) {
                  {{ d.decision | label }}
                  @if (d.late) {
                    <span class="badge text-bg-danger ms-1">Late</span>
                  }
                } @else {
                  -
                }
              </td>
            </tr>
          } @empty {
            @if (!error()) {
              <tr>
                <td colspan="5" class="text-center text-secondary py-4">No breach reports</td>
              </tr>
            }
          }
        </tbody>
      </table>
    </div>
  `,
})
export class BreachList {
  private readonly api = inject(BreachReportApi);

  protected readonly statuses = REPORT_STATUSES;
  protected readonly status = signal<ReportStatus | ''>('DRAFT');
  protected readonly reports = signal<ReportView[]>([]);
  protected readonly error = signal<string | null>(null);
  private readonly now = new Date();

  constructor() {
    this.load();
  }

  protected show(status: ReportStatus | ''): void {
    this.status.set(status);
    this.load();
  }

  protected state(v: ReportView): DeadlineState {
    return deadlineState(v.report, this.now);
  }

  protected left(v: ReportView): number | null {
    return hoursLeft(v.report, this.now);
  }

  protected tone(state: DeadlineState): string {
    return state === 'overdue' || state === 'urgent' ? 'text-danger' : '';
  }

  private load(): void {
    this.api.list(this.status() || undefined).subscribe({
      next: (reports) => {
        this.reports.set(reports);
        this.error.set(null);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
