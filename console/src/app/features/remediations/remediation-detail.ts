import { DatePipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { RemediationApi, RemediationItem, RunView } from '../../core/api/remediations';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { PersonPipe } from '../../shared/person';
import { StatusBadge } from '../../shared/status-badge';

/** Corrected answers of one recall, for the steward who approves them in the review queue. */
@Component({
  selector: 'rc-remediation-detail',
  imports: [DatePipe, RouterLink, ErrorAlert, StatusBadge, PersonPipe],
  templateUrl: './remediation-detail.html',
})
export class RemediationDetail implements OnInit {
  private readonly api = inject(RemediationApi);

  readonly id = input.required<string>();

  protected readonly view = signal<RunView | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly showAll = signal(false);

  protected readonly run = computed(() => this.view()?.run ?? null);
  protected readonly editable = computed(() => this.run()?.status === 'PROPOSED');
  protected readonly items = computed(() => {
    const items = this.view()?.items ?? [];
    return this.showAll() ? items : items.filter((i) => i.outcome === 'CHANGED');
  });
  protected readonly sending = computed(
    () => (this.view()?.items ?? []).filter((i) => i.outcome === 'CHANGED' && !i.excluded).length,
  );

  ngOnInit(): void {
    this.load();
  }

  protected toggle(item: RemediationItem): void {
    this.busy.set(true);
    this.api.exclude(this.id(), item.answerId, !item.excluded).subscribe({
      next: () => {
        this.busy.set(false);
        this.load();
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(problemMessage(e));
      },
    });
  }

  private load(): void {
    this.api.get(this.id()).subscribe({
      next: (v) => {
        this.error.set(null);
        this.view.set(v);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
