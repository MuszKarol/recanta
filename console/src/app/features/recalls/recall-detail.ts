import { DOCUMENT, DatePipe, DecimalPipe } from '@angular/common';
import {
  Component,
  DestroyRef,
  computed,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable, forkJoin, fromEvent, interval, merge, of } from 'rxjs';
import { catchError, filter } from 'rxjs/operators';
import { AuthService } from '../../core/auth';
import {
  EXPOSURE_LEVELS,
  ExposureLevel,
  ExposurePage,
  Impact,
  ImpactSummary,
  MessagePreview,
  PartyType,
  Recall,
  RecallApi,
  RecallNotification,
  Revocation,
} from '../../core/api/recalls';
import { RemediationApi, RemediationRun } from '../../core/api/remediations';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { PersonPipe } from '../../shared/person';
import { StatusBadge, statusLabel } from '../../shared/status-badge';
import {
  RECALL_STEPS,
  availableActions,
  breachDeadline,
  hoursLeft,
  isFinal,
  missingRoles,
  stepIndex,
} from './recall-rules';
import { LabelPipe } from '../../shared/label';

const REFRESH_MS = 10_000;
const PAGE_SIZE = 25;

@Component({
  selector: 'rc-recall-detail',
  imports: [
    DatePipe,
    DecimalPipe,
    FormsModule,
    RouterLink,
    StatusBadge,
    ErrorAlert,
    PersonPipe,
    LabelPipe,
  ],
  templateUrl: './recall-detail.html',
  styleUrl: './recall-detail.scss',
})
export class RecallDetail {
  private readonly api = inject(RecallApi);
  private readonly remediationApi = inject(RemediationApi);
  private readonly auth = inject(AuthService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly document = inject(DOCUMENT);

  readonly id = input.required<string>();

  protected readonly steps = RECALL_STEPS;
  protected readonly label = statusLabel;
  protected readonly levels = EXPOSURE_LEVELS;
  protected readonly partyTypes: PartyType[] = [
    'AGENT',
    'USER',
    'EXTERNAL',
    'ARTIFACT',
    'DOCUMENT_VERSION',
  ];

  protected readonly recall = signal<Recall | null>(null);
  protected readonly impact = signal<Impact | null>(null);
  protected readonly derived = computed(
    () => this.impact()?.targets.filter((t) => (t.depth ?? 0) > 0).length ?? 0,
  );
  protected readonly exposures = signal<ExposurePage | null>(null);
  protected readonly revocations = signal<Revocation[]>([]);
  protected readonly notifications = signal<RecallNotification[]>([]);
  protected readonly remediation = signal<RemediationRun | null>(null);
  protected readonly sample = signal<MessagePreview | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly now = signal(new Date());

  protected readonly minLevel = signal<ExposureLevel | null>(null);
  protected readonly partyType = signal<PartyType | null>(null);
  protected readonly page = signal(0);
  protected reason = '';

  protected metrics(s: ImpactSummary): { label: string; value: number }[] {
    return [
      { label: 'Agents', value: s.agents },
      { label: 'Users', value: s.users },
      { label: 'External', value: s.external },
      { label: 'Answers', value: s.answers },
      { label: 'Artifacts', value: s.artifacts },
      { label: 'Data subjects', value: s.dataSubjects },
    ];
  }

  protected readonly actions = computed(() => {
    const r = this.recall();
    return r ? availableActions(r, this.auth.userId()) : null;
  });
  protected readonly current = computed(() => {
    const r = this.recall();
    return r ? stepIndex(r.status) : 0;
  });
  protected readonly missing = computed(() => {
    const r = this.recall();
    return r ? missingRoles(r) : [];
  });
  protected readonly deadline = computed(() => {
    const r = this.recall();
    return r ? breachDeadline(r) : null;
  });
  protected readonly deadlineHours = computed(() => {
    const d = this.deadline();
    return d ? hoursLeft(d, this.now()) : null;
  });
  protected readonly pages = computed(() => {
    const p = this.exposures();
    return p ? Math.max(1, Math.ceil(p.total / p.size)) : 1;
  });

  constructor() {
    effect(() => {
      const id = this.id();
      untracked(() => this.reload(id));
    });
    // a hidden tab stops polling and catches up when it is shown again
    merge(interval(REFRESH_MS), fromEvent(this.document, 'visibilitychange'))
      .pipe(
        filter(() => !this.document.hidden),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => {
        this.now.set(new Date());
        const r = this.recall();
        if (r && !isFinal(r.status) && !this.busy()) {
          this.reload(r.recallId);
        }
      });
  }

  protected loadExposures(): void {
    const r = this.recall();
    if (!r?.impactId) {
      return;
    }
    this.api
      .exposures(r.recallId, {
        minLevel: this.minLevel(),
        type: this.partyType(),
        page: this.page(),
        size: PAGE_SIZE,
      })
      .subscribe({
        next: (p) => this.exposures.set(p),
        error: (e) => this.error.set(problemMessage(e)),
      });
  }

  protected filterExposures(): void {
    this.page.set(0);
    this.loadExposures();
  }

  protected goTo(page: number): void {
    this.page.set(page);
    this.loadExposures();
  }

  protected approve(): void {
    this.act(this.api.approve(this.id()));
  }

  protected cancel(): void {
    this.act(this.api.cancel(this.id(), this.reason.trim() || 'Cancelled in console'));
  }

  protected close(): void {
    this.act(this.api.close(this.id(), this.reason.trim() || 'Closed in console'));
  }

  protected preview(): void {
    this.api.sample(this.id()).subscribe({
      next: (s) => this.sample.set(s),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  protected approveNotifications(): void {
    this.act(this.api.approveNotifications(this.id()));
  }

  private act(call: Observable<Recall>): void {
    this.busy.set(true);
    call.subscribe({
      next: (r) => {
        this.recall.set(r);
        this.reason = '';
        this.error.set(null);
        this.busy.set(false);
        this.reload(r.recallId);
      },
      error: (e) => {
        this.error.set(problemMessage(e));
        this.busy.set(false);
      },
    });
  }

  private reload(id: string): void {
    this.api.get(id).subscribe({
      next: (r) => {
        const impactChanged = r.impactId !== this.recall()?.impactId;
        this.recall.set(r);
        this.error.set(null);
        if (impactChanged && r.impactId) {
          this.api.impact(id).subscribe({ next: (i) => this.impact.set(i) });
          this.loadExposures();
        }
        forkJoin({
          revocations: this.api.revocations(id).pipe(catchError(() => of([] as Revocation[]))),
          notifications: this.api
            .notifications(id)
            .pipe(catchError(() => of([] as RecallNotification[]))),
          remediations: this.remediationApi
            .forRecall(id)
            .pipe(catchError(() => of([] as RemediationRun[]))),
        }).subscribe(({ revocations, notifications, remediations }) => {
          this.revocations.set(revocations);
          this.notifications.set(notifications);
          this.remediation.set(remediations.at(-1) ?? null);
        });
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
