import { DatePipe } from '@angular/common';
import { Component, effect, inject, input, signal, untracked } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  CatalogApi,
  DocumentDetails,
  DocumentVersion,
  VersionCleaning,
  VersionScreening,
} from '../../core/api/catalog';
import { PipelineApi, PipelineRun } from '../../core/api/pipeline';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { fileName } from '../../shared/file-name';
import { PersonPipe } from '../../shared/person';
import { StatusBadge } from '../../shared/status-badge';
import { PipelineTimeline } from '../pipeline/pipeline-timeline';
import { cleaningFor, issueLabel, residualTotal, screeningFor } from './screening-rules';
import { LabelPipe } from '../../shared/label';

const WITHDRAWABLE = new Set(['PUBLISHED', 'INDEXED', 'APPROVED', 'IN_REVIEW']);

@Component({
  selector: 'rc-document-detail',
  imports: [
    DatePipe,
    FormsModule,
    RouterLink,
    StatusBadge,
    ErrorAlert,
    PipelineTimeline,
    PersonPipe,
    LabelPipe,
  ],
  template: `
    <rc-error [message]="error()" />
    @if (details(); as d) {
      <div class="crumb">
        <a routerLink="/spaces">Spaces</a> /
        <a [routerLink]="['/spaces', d.document.spaceId]">{{ d.spaceName }}</a>
      </div>
      <h1 class="page-title mb-2">{{ d.document.title }}</h1>
      <p class="page-meta mb-4">
        <span class="mono">{{ d.document.id }}</span> &middot;
        <span [title]="d.document.source">{{ fileName(d.document.source) }}</span>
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
                  <button
                    type="button"
                    class="btn btn-link p-0"
                    [attr.aria-expanded]="openPipeline() === v.id"
                    (click)="togglePipeline(v)"
                  >
                    Pipeline
                  </button>
                </td>
                <td><rc-status [value]="v.status" /></td>
                <td>{{ v.classification | label }}</td>
                <td>
                  <span class="text-nowrap">{{ v.createdAt | date: 'd MMM y, HH:mm' }}</span>
                  <div class="small text-secondary">by {{ v.createdBy | person }}</div>
                </td>
                <td>
                  @if (v.recallId) {
                    <a class="mono" [routerLink]="['/recalls', v.recallId]">{{ v.recallId }}</a>
                  }
                </td>
                <td>
                  @if (canWithdraw(v)) {
                    <div class="input-group">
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
              @if (cleaning(d, v); as c) {
                <tr>
                  <td colspan="6" class="small">
                    <span class="text-secondary me-2">Cleaning</span>
                    <span
                      class="badge me-2"
                      [class.text-bg-light]="c.qualityIssues.length === 0"
                      [class.border]="c.qualityIssues.length === 0"
                      [class.text-bg-warning]="c.qualityIssues.length > 0"
                      >Quality {{ c.qualityScore }}</span
                    >
                    @for (i of c.qualityIssues; track i) {
                      <span class="text-secondary me-2">{{ label(i) }}</span>
                    }
                    @if (c.duplicateOf) {
                      <span class="badge text-bg-danger me-2">{{
                        c.exactDuplicate ? 'Duplicate' : 'Near duplicate'
                      }}</span>
                      <span class="mono">{{ c.duplicateOf }}</span>
                    }
                  </td>
                </tr>
              }
              @if (screening(d, v); as s) {
                <tr>
                  <td colspan="6" class="small">
                    <span class="text-secondary me-2">Steward agent</span>
                    @if (!s.screened) {
                      <span class="badge text-bg-warning me-2">Not fully screened</span>
                    }
                    @if (residual(s); as n) {
                      <span class="badge text-bg-danger me-2">Residual PII: {{ n }}</span>
                    }
                    @if (s.suggestedClassification; as c) {
                      <span class="badge text-bg-light border me-2"
                        >Suggested: {{ c | label }}</span
                      >
                    }
                    @if (s.summary) {
                      <span>{{ s.summary }}</span>
                    }
                    @if (s.keywords.length) {
                      <span class="text-secondary"> &middot; {{ s.keywords.join(', ') }}</span>
                    }
                    @if (s.note) {
                      <div class="text-secondary">{{ s.note }}</div>
                    }
                  </td>
                </tr>
              }
              @if (openPipeline() === v.id) {
                <tr>
                  <td colspan="6" class="bg-body-tertiary">
                    @if (pipeline(); as run) {
                      <rc-pipeline-timeline [run]="run" />
                    } @else {
                      <span class="small text-secondary">{{ pipelineMissing() }}</span>
                    }
                  </td>
                </tr>
              }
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
  protected readonly fileName = fileName;

  private readonly api = inject(CatalogApi);
  private readonly pipelines = inject(PipelineApi);

  readonly id = input.required<string>();

  protected readonly details = signal<DocumentDetails | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly reasons: Record<string, string> = {};
  protected readonly openPipeline = signal<string | null>(null);
  protected readonly pipeline = signal<PipelineRun | null>(null);
  protected readonly pipelineMissing = signal('Loading');

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.load(id));
    });
  }

  protected cleaning(d: DocumentDetails, v: DocumentVersion): VersionCleaning | undefined {
    return cleaningFor(d, v.id);
  }

  protected label(issue: string): string {
    return issueLabel(issue);
  }

  protected screening(d: DocumentDetails, v: DocumentVersion): VersionScreening | undefined {
    return screeningFor(d, v.id);
  }

  protected residual(s: VersionScreening): number {
    return residualTotal(s);
  }

  protected canWithdraw(version: DocumentVersion): boolean {
    return WITHDRAWABLE.has(version.status);
  }

  protected togglePipeline(version: DocumentVersion): void {
    if (this.openPipeline() === version.id) {
      this.openPipeline.set(null);
      return;
    }
    this.openPipeline.set(version.id);
    this.pipeline.set(null);
    this.pipelineMissing.set('Loading');
    this.pipelines.get(version.id).subscribe({
      next: (run) => this.pipeline.set(run),
      error: () =>
        this.pipelineMissing.set('Not tracked: the version entered the pipeline earlier'),
    });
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
