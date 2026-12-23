import { DatePipe, KeyValuePipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { AuditApi, AuditCheck, AuditEntry, AuditFilter } from '../../core/api/audit';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { LabelPipe } from '../../shared/label';

const PAGE_SIZE = 50;

@Component({
  selector: 'rc-action-log',
  imports: [DatePipe, KeyValuePipe, FormsModule, ErrorAlert, LabelPipe],
  template: `
    <h1 class="page-title">Action log</h1>
    @if (forbidden()) {
      <div class="card card-body empty-state">
        <h2 class="section-title">No access</h2>
        <p class="text-secondary mb-0">The action log is open to the DPO and auditor roles.</p>
      </div>
    } @else {
      <rc-error [message]="error()" />
      <div class="row g-3 mb-3">
        <div class="col-lg-8">
          <form class="card card-body h-100" (ngSubmit)="search()">
            <div class="row g-2">
              <div class="col-md-4">
                <label class="form-label small" for="actor">Actor</label>
                <input
                  id="actor"
                  name="actor"
                  class="form-control mono"
                  [(ngModel)]="filter.actorId"
                />
              </div>
              <div class="col-md-4">
                <label class="form-label small" for="action">Action starts with</label>
                <input
                  id="action"
                  name="action"
                  class="form-control mono"
                  placeholder="grant."
                  [(ngModel)]="filter.action"
                />
              </div>
              <div class="col-md-4">
                <label class="form-label small" for="service">Service</label>
                <input
                  id="service"
                  name="service"
                  class="form-control mono"
                  [(ngModel)]="filter.service"
                />
              </div>
              <div class="col-md-4">
                <label class="form-label small" for="resourceType">Resource type</label>
                <input
                  id="resourceType"
                  name="resourceType"
                  class="form-control mono"
                  [(ngModel)]="filter.resourceType"
                />
              </div>
              <div class="col-md-5">
                <label class="form-label small" for="resourceId">Resource id</label>
                <input
                  id="resourceId"
                  name="resourceId"
                  class="form-control mono"
                  [(ngModel)]="filter.resourceId"
                />
              </div>
              <div class="col-md-3 d-flex align-items-end">
                <button type="submit" class="btn btn-primary w-100">Search</button>
              </div>
            </div>
          </form>
        </div>
        <div class="col-lg-4">
          <div class="card card-body h-100">
            <h2 class="section-title">Hash chain</h2>
            @if (check(); as c) {
              @if (c.firstBrokenSeq !== null) {
                <div class="text-danger">Broken at entry {{ c.firstBrokenSeq }}</div>
              } @else if (c.firstMismatchedAnchorSeq !== null) {
                <div class="text-danger">
                  Does not match the archived anchor at entry {{ c.firstMismatchedAnchorSeq }}
                </div>
              } @else {
                <div class="text-success">
                  Intact: {{ c.checked }} entries, {{ c.anchorsChecked }} archived anchors
                </div>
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
      <div class="card" tabindex="0" role="region" aria-label="Recorded actions">
        <table class="table table-sm mb-0">
          <thead>
            <tr>
              <th scope="col">#</th>
              <th scope="col">Time</th>
              <th scope="col">Service</th>
              <th scope="col">Actor</th>
              <th scope="col">Action</th>
              <th scope="col">Resource</th>
              <th scope="col">Outcome</th>
              <th scope="col">Details</th>
            </tr>
          </thead>
          <tbody>
            @for (e of entries(); track e.seq) {
              <tr>
                <td>{{ e.seq }}</td>
                <td class="text-nowrap">{{ e.occurredAt | date: 'yyyy-MM-dd HH:mm:ss' }}</td>
                <td>{{ e.service }}</td>
                <td class="mono">
                  <span class="text-secondary small">{{ e.actorType | label }}</span>
                  {{ e.actorId }}
                </td>
                <td class="mono">{{ e.action }}</td>
                <td class="mono">{{ e.resourceType }} {{ e.resourceId }}</td>
                <td>{{ e.decision ?? '-' }}</td>
                <td class="small">
                  @for (a of e.attributes | keyvalue; track a.key) {
                    <div>
                      <span class="text-secondary">{{ a.key }}</span> {{ a.value }}
                    </div>
                  }
                </td>
              </tr>
            } @empty {
              @if (!error()) {
                <tr>
                  <td colspan="8" class="text-center text-secondary py-4">No actions recorded</td>
                </tr>
              }
            }
          </tbody>
        </table>
      </div>
      @if (next() !== null) {
        <button type="button" class="btn btn-outline-secondary mt-3" (click)="more()">Older</button>
      }
    }
  `,
})
export class ActionLog implements OnInit {
  private readonly api = inject(AuditApi);

  protected filter: AuditFilter = {};
  protected readonly entries = signal<AuditEntry[]>([]);
  protected readonly next = signal<number | null>(null);
  protected readonly check = signal<AuditCheck | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly forbidden = signal(false);

  ngOnInit(): void {
    this.search();
  }

  protected search(): void {
    this.load(undefined, false);
  }

  protected more(): void {
    this.load(this.next() ?? undefined, true);
  }

  protected verify(): void {
    this.api.verify().subscribe({
      next: (c) => this.check.set(c),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  private load(beforeSeq: number | undefined, append: boolean): void {
    this.api.events({ ...this.filter, beforeSeq, limit: PAGE_SIZE }).subscribe({
      next: (page) => {
        this.entries.set(append ? [...this.entries(), ...page.entries] : page.entries);
        this.next.set(page.nextBeforeSeq);
        this.error.set(null);
      },
      error: (e: unknown) => {
        if (e instanceof HttpErrorResponse && e.status === 403) {
          this.forbidden.set(true);
        } else {
          this.error.set(problemMessage(e));
        }
      },
    });
  }
}
