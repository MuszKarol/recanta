import { Component, inject, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { RECALL_TYPES, RecallApi, RecallType, SEVERITIES, Severity } from '../../core/api/recalls';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { parseIds } from './recall-rules';
import { LabelPipe } from '../../shared/label';

const TYPE_HINTS: Record<RecallType, string> = {
  ERROR: 'Blocks the knowledge and notifies people who received answers.',
  OUTDATED: 'Nothing is blocked; people who saw citations learn about the new version.',
  LEAK: 'Blocks the knowledge, freezes the spaces and starts the 72-hour GDPR clock.',
  UNAUTHORIZED: 'Blocks the knowledge that reached agents without the right grant.',
  POISONED: 'Blocks content with manipulated instructions.',
};

@Component({
  selector: 'rc-recall-new',
  imports: [ReactiveFormsModule, RouterLink, ErrorAlert, LabelPipe],
  templateUrl: './recall-new.html',
})
export class RecallNew {
  private readonly api = inject(RecallApi);
  private readonly router = inject(Router);

  protected readonly types = RECALL_TYPES;
  protected readonly severities = SEVERITIES;
  protected readonly hints = TYPE_HINTS;
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = inject(NonNullableFormBuilder).group({
    type: this.types[0] as RecallType,
    severity: 'MEDIUM' as Severity,
    reason: ['', [Validators.required, Validators.maxLength(2000)]],
    versionIds: '',
    documentIds: '',
    spaceIds: '',
    replacementVersionId: '',
    awarenessAt: '',
  });

  protected scopeIsEmpty(): boolean {
    const v = this.form.getRawValue();
    return [v.versionIds, v.documentIds, v.spaceIds].every((text) => parseIds(text).length === 0);
  }

  protected submit(): void {
    if (this.form.invalid || this.scopeIsEmpty()) {
      this.form.markAllAsTouched();
      return;
    }
    const v = this.form.getRawValue();
    this.saving.set(true);
    this.api
      .open({
        type: v.type,
        severity: v.severity,
        reason: v.reason.trim(),
        scope: {
          versionIds: parseIds(v.versionIds),
          documentIds: parseIds(v.documentIds),
          spaceIds: parseIds(v.spaceIds),
          agentIds: [],
          from: null,
          to: null,
        },
        replacementVersionId: v.replacementVersionId.trim() || null,
        awarenessAt: v.awarenessAt ? new Date(v.awarenessAt).toISOString() : null,
      })
      .subscribe({
        next: (recall) => this.router.navigate(['/recalls', recall.recallId]),
        error: (e) => {
          this.error.set(problemMessage(e));
          this.saving.set(false);
        },
      });
  }
}
