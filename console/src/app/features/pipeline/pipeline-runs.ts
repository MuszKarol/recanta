import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { ListedRun, PipelineApi, RUN_STATES, RunState } from '../../core/api/pipeline';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';
import { stageLabel, waiting } from './pipeline-rules';
import { LabelPipe } from '../../shared/label';

@Component({
  selector: 'rc-pipeline-runs',
  imports: [DatePipe, FormsModule, RouterLink, ErrorAlert, StatusBadge, LabelPipe],
  template: `
    <div class="d-flex align-items-center justify-content-between mb-3">
      <h1 class="page-title mb-0">Pipeline</h1>
      <div>
        <label class="visually-hidden" for="run-state">State</label>
        <select
          id="run-state"
          class="form-select"
          [ngModel]="state()"
          (ngModelChange)="show($event)"
        >
          @for (s of states; track s) {
            <option [value]="s">{{ s | label }}</option>
          }
          <option value="">All states</option>
        </select>
      </div>
    </div>
    <rc-error [message]="error()" />
    <div class="card">
      <table class="table mb-0">
        <thead>
          <tr>
            <th scope="col">Document</th>
            <th scope="col">State</th>
            <th scope="col">Stage</th>
            <th scope="col">Waiting</th>
            <th scope="col">Started</th>
          </tr>
        </thead>
        <tbody>
          @for (r of runs(); track r.versionId) {
            <tr>
              <td class="title-cell">
                <a
                  class="text-truncate"
                  [routerLink]="['/documents', r.documentId]"
                  [title]="r.title"
                >
                  {{ r.title }} v{{ r.number }}
                </a>
                <div class="mono text-truncate">{{ r.versionId }}</div>
              </td>
              <td><rc-status [value]="r.state" /></td>
              <td>{{ label(r.stage) }}</td>
              <td [class.text-danger]="r.state === 'STALLED'">{{ wait(r) ?? '-' }}</td>
              <td class="text-nowrap">{{ r.startedAt | date: 'd MMM y, HH:mm' }}</td>
            </tr>
          } @empty {
            @if (!error()) {
              <tr>
                <td colspan="5" class="text-center text-secondary py-4">No runs</td>
              </tr>
            }
          }
        </tbody>
      </table>
    </div>
  `,
})
export class PipelineRuns {
  private readonly api = inject(PipelineApi);

  protected readonly states = RUN_STATES;
  protected readonly state = signal<RunState | ''>('STALLED');
  protected readonly runs = signal<ListedRun[]>([]);
  protected readonly error = signal<string | null>(null);
  protected readonly label = stageLabel;
  private readonly now = new Date();

  constructor() {
    this.load();
  }

  protected show(state: RunState | ''): void {
    this.state.set(state);
    this.load();
  }

  protected wait(run: ListedRun): string | null {
    return waiting(run, this.now);
  }

  private load(): void {
    this.api.runs(this.state() || undefined).subscribe({
      next: (runs) => {
        this.runs.set(runs);
        this.error.set(null);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
