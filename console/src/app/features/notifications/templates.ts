import { DatePipe } from '@angular/common';
import { Component, ElementRef, computed, inject, signal, viewChild } from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  NotificationTemplate,
  NotificationTemplateApi,
  RECALL_TYPES,
  RecallType,
  RenderedMessage,
} from '../../core/api/notifications';
import { AuthService } from '../../core/auth';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';
import { PLACEHOLDERS, SAMPLE_VALUES, templateProblems } from './template-rules';

@Component({
  selector: 'rc-notification-templates',
  imports: [DatePipe, FormsModule, ErrorAlert, StatusBadge],
  template: `
    <h1 class="page-title">Notification templates</h1>
    <rc-error [message]="error()" />
    <div class="btn-group mb-3" role="group" aria-label="Recall type">
      @for (t of types; track t) {
        <button
          type="button"
          class="btn btn-outline-primary"
          [class.active]="type() === t"
          [attr.aria-pressed]="type() === t"
          (click)="select(t)"
        >
          {{ t.toLowerCase() }}
        </button>
      }
    </div>

    <div class="row g-3">
      <div class="col-lg-5">
        <div class="card">
          <div class="card-header fw-semibold">Versions</div>
          <ul class="list-group list-group-flush">
            @for (t of versions(); track t.templateId) {
              <li class="list-group-item" [class.bg-light]="previewed() === t.templateId">
                <div class="d-flex justify-content-between align-items-center">
                  <span>
                    <span class="fw-semibold">v{{ t.version }}</span>
                    <rc-status class="ms-1" [value]="t.status" />
                  </span>
                  <span class="small text-secondary">{{ t.createdAt | date: 'yyyy-MM-dd' }}</span>
                </div>
                <div class="small text-truncate" [title]="t.subject">{{ t.subject }}</div>
                <div class="small text-secondary">
                  by {{ who(t.authorId) }}
                  @if (t.approverId) {
                    &middot; approved by {{ who(t.approverId) }}
                  }
                </div>
                <div class="d-flex gap-1 mt-2">
                  <button type="button" class="btn btn-sm btn-outline-secondary" (click)="edit(t)">
                    Edit as new draft
                  </button>
                  <button type="button" class="btn btn-sm btn-outline-secondary" (click)="show(t)">
                    Preview
                  </button>
                  @if (t.status === 'DRAFT') {
                    <button
                      type="button"
                      class="btn btn-sm btn-primary"
                      [disabled]="busy() || mine(t)"
                      [title]="mine(t) ? 'Another person must approve your draft' : ''"
                      (click)="approve(t)"
                    >
                      Approve
                    </button>
                  }
                </div>
              </li>
            } @empty {
              <li class="list-group-item text-secondary">No template for this type yet</li>
            }
          </ul>
        </div>
      </div>

      <div class="col-lg-7">
        <form class="card card-body mb-3" (ngSubmit)="save()">
          <div class="mb-3">
            <label class="form-label" for="tpl-subject">Subject</label>
            <input
              id="tpl-subject"
              name="subject"
              class="form-control"
              [ngModel]="subject()"
              (ngModelChange)="subject.set($event)"
            />
          </div>
          <div class="mb-2">
            <label class="form-label" for="tpl-body">Body</label>
            <textarea
              #bodyArea
              id="tpl-body"
              name="body"
              rows="12"
              class="form-control mono small"
              [ngModel]="body()"
              (ngModelChange)="body.set($event)"
            ></textarea>
          </div>
          <div class="d-flex flex-wrap gap-1 mb-3" aria-label="Insert placeholder">
            @for (p of placeholders; track p) {
              <button type="button" class="btn btn-sm btn-light border mono" (click)="insert(p)">
                {{ '{{' + p + '}}' }}
              </button>
            }
          </div>
          @if (problems().length && (subject() || body())) {
            <ul class="small text-danger mb-3">
              @for (p of problems(); track p) {
                <li>{{ p }}</li>
              }
            </ul>
          }
          <div>
            <button type="submit" class="btn btn-primary" [disabled]="busy() || problems().length">
              Save as draft v{{ nextVersion() }}
            </button>
          </div>
        </form>

        @if (preview(); as m) {
          <div class="card">
            <div class="card-header fw-semibold">Preview with sample values</div>
            <div class="card-body">
              <div class="fw-semibold mb-2">{{ m.subject }}</div>
              <div class="small" style="white-space: pre-wrap">{{ m.body }}</div>
            </div>
          </div>
        }
      </div>
    </div>
  `,
})
export class NotificationTemplates {
  private readonly api = inject(NotificationTemplateApi);
  private readonly auth = inject(AuthService);
  private readonly bodyArea = viewChild<ElementRef<HTMLTextAreaElement>>('bodyArea');

  protected readonly types = RECALL_TYPES;
  protected readonly placeholders = PLACEHOLDERS;
  protected readonly type = signal<RecallType>('ERROR');
  protected readonly all = signal<NotificationTemplate[]>([]);
  protected readonly versions = computed(() =>
    this.all()
      .filter((t) => t.recallType === this.type())
      .sort((a, b) => b.version - a.version),
  );
  protected readonly nextVersion = computed(() => (this.versions()[0]?.version ?? 0) + 1);
  protected readonly subject = signal('');
  protected readonly body = signal('');
  protected readonly problems = computed(() => templateProblems(this.subject(), this.body()));
  protected readonly preview = signal<RenderedMessage | null>(null);
  protected readonly previewed = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);

  constructor() {
    this.load(true);
  }

  protected select(type: RecallType): void {
    this.type.set(type);
    this.startFromCurrent();
  }

  protected who(userId: string): string {
    return userId === this.auth.userId() ? 'you' : userId.slice(0, 8);
  }

  protected mine(t: NotificationTemplate): boolean {
    return t.authorId === this.auth.userId();
  }

  protected edit(t: NotificationTemplate): void {
    this.subject.set(t.subject);
    this.body.set(t.body);
  }

  protected show(t: NotificationTemplate): void {
    this.api.preview(t.recallType, t.templateId, SAMPLE_VALUES).subscribe({
      next: (m) => {
        this.preview.set(m);
        this.previewed.set(t.templateId);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  protected insert(name: string): void {
    const text = `{{${name}}}`;
    const area = this.bodyArea()?.nativeElement;
    const value = this.body();
    const at = area ? area.selectionStart : value.length;
    const end = area ? area.selectionEnd : value.length;
    this.body.set(value.slice(0, at) + text + value.slice(end));
    if (area) {
      queueMicrotask(() => {
        area.focus();
        area.setSelectionRange(at + text.length, at + text.length);
      });
    }
  }

  protected save(): void {
    this.busy.set(true);
    this.api.draft(this.type(), this.subject().trim(), this.body().trim()).subscribe({
      next: (t) => {
        this.busy.set(false);
        this.error.set(null);
        this.show(t);
        this.load(false);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(problemMessage(e));
      },
    });
  }

  protected approve(t: NotificationTemplate): void {
    this.busy.set(true);
    this.api.approve(t.templateId).subscribe({
      next: () => {
        this.busy.set(false);
        this.error.set(null);
        this.load(false);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(problemMessage(e));
      },
    });
  }

  private startFromCurrent(): void {
    const current =
      this.versions().find((t) => t.status === 'APPROVED') ?? this.versions()[0] ?? null;
    this.subject.set(current?.subject ?? '');
    this.body.set(current?.body ?? '');
    this.preview.set(null);
    this.previewed.set(null);
  }

  private load(resetEditor: boolean): void {
    this.api.list().subscribe({
      next: (templates) => {
        this.all.set(templates);
        if (resetEditor) {
          this.startFromCurrent();
        }
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
