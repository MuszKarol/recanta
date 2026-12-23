import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { Observable } from 'rxjs';
import {
  BREACH_RISKS,
  BreachDecision,
  BreachReportApi,
  BreachRisk,
  DataSubjects,
  EXPORT_FORMATS,
  ExportFormat,
  ExportRecord,
  ReportView,
} from '../../core/api/breach-reports';
import { blobProblemMessage, problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';
import { allowedDecisions, deadlineState, hoursLeft, needsDelayReason } from './breach-rules';
import { LabelPipe } from '../../shared/label';

@Component({
  selector: 'rc-breach-detail',
  imports: [DatePipe, DecimalPipe, FormsModule, RouterLink, ErrorAlert, StatusBadge, LabelPipe],
  templateUrl: './breach-detail.html',
})
export class BreachDetail implements OnInit {
  private readonly api = inject(BreachReportApi);

  readonly id = input.required<string>();

  protected readonly view = signal<ReportView | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly subjects = signal<DataSubjects | null>(null);
  protected readonly risks = BREACH_RISKS;
  protected readonly formats = EXPORT_FORMATS;

  protected readonly report = computed(() => this.view()?.report ?? null);
  protected readonly facts = computed(() => this.view()?.current?.facts ?? null);
  protected readonly assessment = computed(() => this.view()?.current?.assessment ?? null);
  protected readonly draft = computed(() => this.report()?.status === 'DRAFT');
  protected readonly deadline = computed(() => {
    const r = this.report();
    return r ? deadlineState(r, new Date()) : 'none';
  });
  protected readonly hoursLeft = computed(() => {
    const r = this.report();
    return r ? hoursLeft(r, new Date()) : null;
  });
  protected readonly late = computed(() => {
    const r = this.report();
    return r ? needsDelayReason(r, new Date()) : false;
  });
  protected readonly decisions = computed(() => allowedDecisions(this.assessment()?.risk));

  protected risk: BreachRisk = 'RISK';
  protected consequences = '';
  protected measuresProposed = '';
  protected dpoContact = '';
  protected delayReason = '';
  protected decision: BreachDecision = 'NOTIFY';
  protected justification = '';

  ngOnInit(): void {
    this.load();
  }

  protected refresh(): void {
    this.act(this.api.refresh(this.id()));
  }

  protected assess(): void {
    this.act(
      this.api.assess(this.id(), {
        risk: this.risk,
        consequences: this.consequences.trim(),
        measuresProposed: this.measuresProposed.trim(),
        dpoContact: this.dpoContact.trim(),
        delayReason: this.delayReason.trim() || null,
      }),
    );
  }

  protected decide(): void {
    this.act(this.api.decide(this.id(), this.decision, this.justification.trim()));
  }

  protected listSubjects(): void {
    this.api.dataSubjects(this.id()).subscribe({
      next: (s) => this.subjects.set(s),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  protected export(format: ExportFormat): void {
    this.busy.set(true);
    this.api.export(this.id(), format).subscribe({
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

  protected download(e: ExportRecord): void {
    this.api.download(this.id(), e.exportId).subscribe({
      next: (response) => {
        const name =
          /filename="?([^";]+)"?/.exec(response.headers.get('Content-Disposition') ?? '')?.[1] ??
          `${e.reportId}-v${e.version}.${e.format.toLowerCase()}`;
        const url = URL.createObjectURL(response.body ?? new Blob());
        const link = document.createElement('a');
        link.href = url;
        link.download = name;
        link.click();
        URL.revokeObjectURL(url);
      },
      error: (err) => void blobProblemMessage(err).then((message) => this.error.set(message)),
    });
  }

  private act(call: Observable<ReportView>): void {
    this.busy.set(true);
    call.subscribe({
      next: (v) => {
        this.busy.set(false);
        this.error.set(null);
        this.apply(v);
      },
      error: (e) => {
        this.busy.set(false);
        this.error.set(problemMessage(e));
      },
    });
  }

  private load(): void {
    this.api.get(this.id()).subscribe({
      next: (v) => this.apply(v),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  /** The form starts from the current assessment, or from the drafted facts. */
  private apply(v: ReportView): void {
    this.view.set(v);
    const a = v.current?.assessment;
    this.risk = a?.risk ?? 'RISK';
    this.consequences = a?.consequences ?? '';
    this.measuresProposed = a?.measuresProposed ?? '';
    this.dpoContact = a?.dpoContact ?? v.current?.facts.dpoContact ?? '';
    this.delayReason = a?.delayReason ?? '';
    const allowed = allowedDecisions(a?.risk);
    if (!allowed.includes(this.decision)) {
      this.decision = allowed[0] ?? 'NOTIFY';
    }
  }
}
