import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ChainCheck, ChainedRecord, TraceApi, TraceLookup } from '../../core/api/trace';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';

@Component({
  selector: 'rc-audit',
  imports: [DatePipe, FormsModule, ErrorAlert],
  template: `
    <h1 class="page-title">Usage trace</h1>
    <rc-error [message]="error()" />
    <div class="row g-3 mb-3">
      <div class="col-lg-8">
        <form class="card card-body h-100" (ngSubmit)="lookup()">
          <div class="fw-semibold mb-2">Usage trace</div>
          <div class="input-group">
            <label class="visually-hidden" for="kind">Look up by</label>
            <select
              id="kind"
              name="kind"
              class="form-select"
              style="max-width: 11rem"
              [(ngModel)]="kind"
            >
              <option value="documents">Document</option>
              <option value="subjects">Data subject</option>
              <option value="requests">Request</option>
            </select>
            <label class="visually-hidden" for="ref">Id</label>
            <input
              id="ref"
              name="ref"
              class="form-control mono"
              placeholder="Id"
              [(ngModel)]="ref"
            />
            <button type="submit" class="btn btn-primary" [disabled]="!ref.trim()">Search</button>
          </div>
        </form>
      </div>
      <div class="col-lg-4">
        <div class="card card-body h-100">
          <div class="fw-semibold mb-2">Hash chain</div>
          @if (check(); as c) {
            @if (c.firstBrokenSeq === null) {
              <div class="text-success">Intact: {{ c.checked }} records checked</div>
            } @else {
              <div class="text-danger">Broken at record {{ c.firstBrokenSeq }}</div>
            }
            <div class="mono small text-secondary text-truncate">{{ c.lastHash }}</div>
          }
          <button
            type="button"
            class="btn btn-sm btn-outline-primary mt-2 align-self-start"
            (click)="verify()"
          >
            Verify now
          </button>
        </div>
      </div>
    </div>
    @if (records(); as rows) {
      <div class="card">
        <table class="table table-sm mb-0">
          <thead>
            <tr>
              <th scope="col">#</th>
              <th scope="col">Time</th>
              <th scope="col">Event</th>
              <th scope="col">Agent</th>
              <th scope="col">User</th>
              <th scope="col">Document</th>
              <th scope="col">Chunk</th>
              <th scope="col">Outcome</th>
            </tr>
          </thead>
          <tbody>
            @for (row of rows; track row.seq) {
              <tr>
                <td>{{ row.seq }}</td>
                <td>{{ row.record.occurredAt | date: 'yyyy-MM-dd HH:mm:ss' }}</td>
                <td>
                  {{ row.record.type.toLowerCase() }} via {{ row.record.channel.toLowerCase() }}
                </td>
                <td class="mono">{{ row.record.actorId ?? row.record.clientId }}</td>
                <td class="mono">{{ row.record.subjectId }}</td>
                <td class="mono">{{ row.record.documentId ?? '-' }}</td>
                <td class="mono">{{ row.record.chunkId ?? '-' }}</td>
                <td>{{ row.record.denialReason ?? 'served' }}</td>
              </tr>
            } @empty {
              <tr>
                <td colspan="8" class="text-center text-secondary py-4">No usage recorded</td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }
  `,
})
export class Audit {
  private readonly api = inject(TraceApi);

  protected kind: TraceLookup = 'documents';
  protected ref = '';
  protected readonly records = signal<ChainedRecord[] | null>(null);
  protected readonly check = signal<ChainCheck | null>(null);
  protected readonly error = signal<string | null>(null);

  protected lookup(): void {
    this.api.lookup(this.kind, this.ref.trim()).subscribe({
      next: (rows) => {
        this.records.set(rows);
        this.error.set(null);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  protected verify(): void {
    this.api.verify().subscribe({
      next: (c) => this.check.set(c),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
