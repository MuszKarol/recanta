import { DatePipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CatalogApi, KnowledgeDocument, KnowledgeSpace, Upload } from '../../core/api/catalog';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { LabelPipe } from '../../shared/label';
import { StatusBadge } from '../../shared/status-badge';

/** Last path segment of a storage key, for display; the full key stays in the tooltip. */
export function fileName(source: string): string {
  return source.slice(source.lastIndexOf('/') + 1) || source;
}

@Component({
  selector: 'rc-space-detail',
  imports: [DatePipe, FormsModule, RouterLink, ErrorAlert, LabelPipe, StatusBadge],
  styles: `
    .title-cell {
      min-width: 12rem;
    }
  `,
  template: `
    <div class="crumb"><a routerLink="/spaces">Spaces</a></div>
    <rc-error [message]="error()" />
    @if (space(); as s) {
      <h1 class="page-title mb-2">{{ s.name }}</h1>
      <div class="d-flex flex-wrap align-items-center gap-2 mb-4 text-secondary small">
        <rc-status [value]="s.frozen ? 'FROZEN' : 'ACTIVE'" />
        <span>{{ s.defaultClassification | label }}</span>
        <span>·</span>
        <span>Review {{ s.reviewPolicy.reviewRequired ? 'required' : 'automatic' }}</span>
        <span>·</span>
        <span>Kept {{ s.retentionDays }} d</span>
      </div>
      <div class="row g-3 mb-3">
        <div class="col-lg-7">
          <div class="card card-body h-100">
            <h2 class="section-title">Upload document</h2>
            <div class="row g-2">
              <div class="col-md-5">
                <label class="visually-hidden" for="title">Title</label>
                <input id="title" class="form-control" placeholder="Title" [(ngModel)]="title" />
              </div>
              <div class="col-md-5">
                <label class="visually-hidden" for="file">File</label>
                <input id="file" type="file" class="form-control" (change)="pick($event)" />
              </div>
              <div class="col-md-2">
                <button
                  type="button"
                  class="btn btn-primary w-100"
                  [disabled]="!file || busy() || s.frozen"
                  (click)="upload(s)"
                >
                  Upload
                </button>
              </div>
            </div>
            <div class="form-text">
              New documents are cleaned and reviewed before agents see them.
            </div>
            @if (uploaded(); as u) {
              <div class="small text-success mt-2">
                Uploaded version {{ u.number }} of <span class="mono">{{ u.documentId }}</span>:
                {{ u.status | label }}
              </div>
            }
          </div>
        </div>
        <div class="col-lg-5">
          <div class="card card-body h-100">
            <h2 class="section-title">{{ s.frozen ? 'Unfreeze space' : 'Freeze space' }}</h2>
            <div class="input-group">
              <label class="visually-hidden" for="freeze">Reason</label>
              <input
                id="freeze"
                class="form-control"
                placeholder="Reason"
                [(ngModel)]="freezeReason"
              />
              <button
                type="button"
                class="btn"
                [class.btn-danger]="!s.frozen"
                [class.btn-outline-secondary]="s.frozen"
                [disabled]="!freezeReason.trim() || busy()"
                (click)="toggleFreeze(s)"
              >
                {{ s.frozen ? 'Unfreeze' : 'Freeze' }}
              </button>
            </div>
            <div class="form-text">A frozen space returns nothing to agents.</div>
          </div>
        </div>
      </div>
      <div class="card">
        <table class="table table-hover mb-0">
          <thead>
            <tr>
              <th scope="col">Title</th>
              <th scope="col">Source</th>
              <th scope="col">Active version</th>
              <th scope="col">Created</th>
            </tr>
          </thead>
          <tbody>
            @for (d of documents(); track d.id) {
              <tr>
                <td class="title-cell">
                  <a [routerLink]="['/documents', d.id]">{{ d.title }}</a>
                </td>
                <td class="mono" [title]="d.source">{{ fileName(d.source) }}</td>
                <td class="mono">{{ d.activeVersionId ?? '-' }}</td>
                <td class="text-nowrap">{{ d.createdAt | date: 'd MMM y' }}</td>
              </tr>
            } @empty {
              @if (!error()) {
                <tr>
                  <td colspan="4" class="text-center text-secondary py-4">No documents</td>
                </tr>
              }
            }
          </tbody>
        </table>
      </div>
    }
  `,
})
export class SpaceDetail {
  protected readonly fileName = fileName;

  private readonly api = inject(CatalogApi);

  readonly id = input.required<string>();

  protected readonly space = signal<KnowledgeSpace | null>(null);
  protected readonly documents = signal<KnowledgeDocument[]>([]);
  protected readonly uploaded = signal<Upload | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected title = '';
  protected freezeReason = '';
  protected file: File | null = null;

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  protected pick(event: Event): void {
    this.file = (event.target as HTMLInputElement).files?.item(0) ?? null;
  }

  protected upload(space: KnowledgeSpace): void {
    if (!this.file) {
      return;
    }
    this.busy.set(true);
    this.api.upload(space.id, this.file, this.title.trim()).subscribe({
      next: (u) => {
        this.uploaded.set(u);
        this.busy.set(false);
        this.title = '';
        this.load(space.id);
      },
      error: (e) => {
        this.error.set(problemMessage(e));
        this.busy.set(false);
      },
    });
  }

  protected toggleFreeze(space: KnowledgeSpace): void {
    this.busy.set(true);
    this.api.setFrozen(space.id, !space.frozen, this.freezeReason.trim()).subscribe({
      next: (s) => {
        this.space.set(s);
        this.freezeReason = '';
        this.busy.set(false);
      },
      error: (e) => {
        this.error.set(problemMessage(e));
        this.busy.set(false);
      },
    });
  }

  private load(id: string): void {
    this.api.space(id).subscribe({
      next: (s) => this.space.set(s),
      error: (e) => this.error.set(problemMessage(e)),
    });
    this.api.documents(id).subscribe({
      next: (d) => this.documents.set(d),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
