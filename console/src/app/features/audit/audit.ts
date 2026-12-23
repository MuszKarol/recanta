import { DatePipe } from '@angular/common';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { ChainCheck, ChainedRecord, TraceApi, TraceLookup, UsageStats } from '../../core/api/trace';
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
          <h2 class="section-title">Find usage</h2>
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
              <option value="agents">Agent</option>
            </select>
            <label class="visually-hidden" for="ref">Id</label>
            <input
              id="ref"
              name="ref"
              class="form-control mono"
              [placeholder]="placeholders[kind]"
              [(ngModel)]="ref"
            />
            <button type="submit" class="btn btn-primary" [disabled]="!ref.trim()">Search</button>
          </div>
        </form>
      </div>
      <div class="col-lg-4">
        <div class="card card-body h-100">
          <h2 class="section-title">Hash chain</h2>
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
            class="btn btn-outline-primary mt-2 align-self-start"
            (click)="verify()"
          >
            Verify now
          </button>
        </div>
      </div>
    </div>
    @if (stats(); as s) {
      <div class="card mb-3">
        <div class="card-body pb-0">
          <div class="d-flex flex-wrap align-items-baseline gap-3 mb-2">
            <div class="fw-semibold">Last 7 days</div>
            <div class="text-secondary small">
              {{ s.byType['RETRIEVED'] ?? 0 }} retrieved, {{ s.byType['CITED'] ?? 0 }} cited
            </div>
          </div>
        </div>
        <div class="row g-0 pb-2">
          <div class="col-lg-6 px-3">
            <table class="table table-sm mb-0">
              <thead>
                <tr>
                  <th scope="col">Agent</th>
                  <th scope="col" class="text-end">Requests</th>
                  <th scope="col" class="text-end">Retrieved</th>
                  <th scope="col" class="text-end">Cited</th>
                </tr>
              </thead>
              <tbody>
                @for (a of s.agents; track a.agentId) {
                  <tr>
                    <td>
                      <button
                        type="button"
                        class="btn btn-link p-0 mono"
                        (click)="show('agents', a.agentId)"
                      >
                        {{ a.agentId }}
                      </button>
                    </td>
                    <td class="text-end">{{ a.requests }}</td>
                    <td class="text-end">{{ a.retrieved }}</td>
                    <td class="text-end">{{ a.cited }}</td>
                  </tr>
                } @empty {
                  @if (!error()) {
                    <tr>
                      <td colspan="4" class="text-secondary">No usage in your spaces</td>
                    </tr>
                  }
                }
              </tbody>
            </table>
          </div>
          <div class="col-lg-6 px-3 border-start">
            <table class="table table-sm mb-0">
              <thead>
                <tr>
                  <th scope="col">Document</th>
                  <th scope="col" class="text-end">Retrieved</th>
                  <th scope="col" class="text-end">Cited</th>
                </tr>
              </thead>
              <tbody>
                @for (d of s.documents; track d.documentId) {
                  <tr>
                    <td>
                      <button
                        type="button"
                        class="btn btn-link p-0 mono"
                        (click)="show('documents', d.documentId)"
                      >
                        {{ d.documentId }}
                      </button>
                    </td>
                    <td class="text-end">{{ d.retrieved }}</td>
                    <td class="text-end">{{ d.cited }}</td>
                  </tr>
                } @empty {
                  @if (!error()) {
                    <tr>
                      <td colspan="3" class="text-secondary">No documents used</td>
                    </tr>
                  }
                }
              </tbody>
            </table>
          </div>
        </div>
      </div>
    }
    @if (records(); as rows) {
      <div class="card" tabindex="0" role="region" aria-label="Usage records">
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
                <td class="text-nowrap">
                  {{ row.record.occurredAt | date: 'yyyy-MM-dd HH:mm:ss' }}
                </td>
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
              @if (!error()) {
                <tr>
                  <td colspan="8" class="text-center text-secondary py-4">No usage recorded</td>
                </tr>
              }
            }
          </tbody>
        </table>
      </div>
    }
  `,
})
export class Audit implements OnInit {
  private readonly api = inject(TraceApi);

  protected readonly placeholders: Record<TraceLookup, string> = {
    documents: 'Document id, e.g. doc_01...',
    subjects: 'Data subject id',
    requests: 'Request id',
    agents: 'Agent id, e.g. support-bot',
  };
  protected kind: TraceLookup = 'documents';
  protected ref = '';
  protected readonly records = signal<ChainedRecord[] | null>(null);
  protected readonly check = signal<ChainCheck | null>(null);
  protected readonly stats = signal<UsageStats | null>(null);
  protected readonly error = signal<string | null>(null);

  ngOnInit(): void {
    this.api.stats().subscribe({
      next: (s) => this.stats.set(s),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  protected show(kind: TraceLookup, ref: string): void {
    this.kind = kind;
    this.ref = ref;
    this.lookup();
  }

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
