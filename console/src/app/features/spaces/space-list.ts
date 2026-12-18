import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import {
  CLASSIFICATIONS,
  CatalogApi,
  Classification,
  KnowledgeSpace,
} from '../../core/api/catalog';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { LabelPipe } from '../../shared/label';
import { StatusBadge } from '../../shared/status-badge';

@Component({
  selector: 'rc-space-list',
  imports: [ReactiveFormsModule, RouterLink, ErrorAlert, LabelPipe, StatusBadge],
  template: `
    <div class="d-flex justify-content-between align-items-center mb-3">
      <h1 class="page-title mb-0">Knowledge spaces</h1>
      <button type="button" class="btn btn-primary" (click)="creating.set(!creating())">
        New space
      </button>
    </div>
    <rc-error [message]="error()" />
    @if (creating()) {
      <form class="card card-body mb-3" [formGroup]="form" (ngSubmit)="create()">
        <div class="row g-3 align-items-end">
          <div class="col-md-4">
            <label class="form-label" for="name">Name</label>
            <input id="name" class="form-control" formControlName="name" />
          </div>
          <div class="col-md-3">
            <label class="form-label" for="classification">Default classification</label>
            <select id="classification" class="form-select" formControlName="defaultClassification">
              @for (c of classifications; track c) {
                <option [value]="c">{{ c | label }}</option>
              }
            </select>
          </div>
          <div class="col-md-2">
            <label class="form-label" for="retention">Retention (days)</label>
            <input
              id="retention"
              type="number"
              min="1"
              class="form-control"
              formControlName="retentionDays"
            />
          </div>
          <div class="col-md-2">
            <div class="form-check">
              <input
                id="review"
                type="checkbox"
                class="form-check-input"
                formControlName="reviewRequired"
              />
              <label class="form-check-label" for="review">Review required</label>
            </div>
          </div>
          <div class="col-md-1">
            <button type="submit" class="btn btn-primary w-100" [disabled]="form.invalid">
              Create
            </button>
          </div>
        </div>
      </form>
    }
    <div class="card">
      <table class="table table-hover mb-0">
        <thead>
          <tr>
            <th scope="col">Name</th>
            <th scope="col">Classification</th>
            <th scope="col">Review</th>
            <th scope="col">Retention</th>
            <th scope="col">State</th>
          </tr>
        </thead>
        <tbody>
          @for (s of spaces(); track s.id) {
            <tr>
              <td>
                <a [routerLink]="['/spaces', s.id]">{{ s.name }}</a>
              </td>
              <td>{{ s.defaultClassification | label }}</td>
              <td>{{ s.reviewPolicy.reviewRequired ? 'Required' : 'Automatic' }}</td>
              <td>{{ s.retentionDays }} d</td>
              <td>
                @if (s.frozen) {
                  <rc-status value="FROZEN" />
                } @else {
                  <rc-status value="ACTIVE" />
                }
              </td>
            </tr>
          } @empty {
            @if (!error()) {
              <tr>
                <td colspan="5" class="text-center text-secondary py-4">No spaces</td>
              </tr>
            }
          }
        </tbody>
      </table>
    </div>
  `,
})
export class SpaceList {
  private readonly api = inject(CatalogApi);

  protected readonly classifications = CLASSIFICATIONS;
  protected readonly spaces = signal<KnowledgeSpace[]>([]);
  protected readonly creating = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly form = inject(NonNullableFormBuilder).group({
    name: ['', [Validators.required, Validators.maxLength(200)]],
    defaultClassification: 'INTERNAL' as Classification,
    retentionDays: [365, [Validators.required, Validators.min(1)]],
    reviewRequired: true,
  });

  constructor() {
    this.load();
  }

  protected create(): void {
    const v = this.form.getRawValue();
    this.api.createSpace({ ...v, name: v.name.trim(), autoApproveMax: null }).subscribe({
      next: () => {
        this.creating.set(false);
        this.form.reset();
        this.load();
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  private load(): void {
    this.api.spaces().subscribe({
      next: (spaces) => this.spaces.set(spaces),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
