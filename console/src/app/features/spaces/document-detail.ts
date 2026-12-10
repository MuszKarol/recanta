import { DatePipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { CatalogApi, DocumentDetails, DocumentVersion } from '../../core/api/catalog';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';

const WITHDRAWABLE = new Set(['PUBLISHED', 'INDEXED', 'APPROVED', 'IN_REVIEW']);

@Component({
  selector: 'rc-document-detail',
  imports: [DatePipe, FormsModule, RouterLink, StatusBadge, ErrorAlert],
  template: `
    <rc-error [message]="error()" />
    @if (details(); as d) {
      <a class="small" [routerLink]="['/spaces', d.document.spaceId]">&larr; Space</a>
      <h1 class="page-title mt-2">{{ d.document.title }}</h1>
      <p class="small text-secondary">
        <span class="mono">{{ d.document.id }}</span> &middot; {{ d.document.source }}
        @if (d.document.tags.length) {
          &middot; {{ d.document.tags.join(', ') }}
        }
      </p>
      <div class="card">
        <table class="table mb-0">
          <thead>
            <tr>
              <th scope="col">Version</th>
              <th scope="col">Status</th>
              <th scope="col">Classification</th>
              <th scope="col">Created</th>
              <th scope="col">Recall</th>
              <th scope="col">Withdraw</th>
            </tr>
          </thead>
          <tbody>
            @for (v of d.versions; track v.id) {
              <tr>
                <td>
                  {{ v.number }}
                  <div class="mono small text-secondary">{{ v.id }}</div>
                </td>
                <td><rc-status [value]="v.status" /></td>
                <td>{{ v.classification.toLowerCase() }}</td>
                <td>{{ v.createdAt | date: 'yyyy-MM-dd HH:mm' }} by {{ v.createdBy }}</td>
                <td>
                  @if (v.recallId) {
                    <a class="mono" [routerLink]="['/recalls', v.recallId]">{{ v.recallId }}</a>
                  }
                </td>
                <td>
                  @if (canWithdraw(v)) {
                    <div class="input-group input-group-sm">
                      <label class="visually-hidden" [for]="'w-' + v.id">Reason</label>
                      <input
                        [id]="'w-' + v.id"
                        class="form-control"
                        placeholder="Reason"
                        [(ngModel)]="reasons[v.id]"
                      />
                      <button
                        type="button"
                        class="btn btn-outline-danger"
                        [disabled]="!reasons[v.id]"
                        (click)="withdraw(v)"
                      >
                        Withdraw
                      </button>
                    </div>
                  }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
      <p class="small text-secondary mt-3">
        Withdrawing hides a version from new answers. To reach answers already given, open a recall.
      </p>
    }
  `,
})
export class DocumentDetail {
  private readonly api = inject(CatalogApi);

  readonly id = input.required<string>();

  protected readonly details = signal<DocumentDetails | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly reasons: Record<string, string> = {};

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  protected canWithdraw(version: DocumentVersion): boolean {
    return WITHDRAWABLE.has(version.status);
  }

  protected withdraw(version: DocumentVersion): void {
    this.api.withdraw(version.id, this.reasons[version.id].trim()).subscribe({
      next: () => this.load(this.id()),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  private load(id: string): void {
    this.api.document(id).subscribe({
      next: (d) => {
        this.details.set(d);
        this.error.set(null);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
