import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import {
  FormsModule,
  NonNullableFormBuilder,
  ReactiveFormsModule,
  Validators,
} from '@angular/forms';
import { Observable } from 'rxjs';
import { Anonymization, GRANT_STATUSES, Grant, GrantApi, GrantStatus } from '../../core/api/grants';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';
import { parseIds } from '../recalls/recall-rules';
import { canRenew, expiresSoon, renewalExpiry } from './grant-rules';
import { LabelPipe } from '../../shared/label';

@Component({
  selector: 'rc-grants',
  imports: [DatePipe, FormsModule, ReactiveFormsModule, StatusBadge, ErrorAlert, LabelPipe],
  templateUrl: './grants.html',
})
export class Grants {
  private readonly api = inject(GrantApi);

  protected readonly grants = signal<Grant[]>([]);
  protected readonly statuses = GRANT_STATUSES;
  /** Pending requests first: this page is also where grants are reviewed. */
  protected readonly status = signal<GrantStatus | ''>('PENDING');
  protected readonly agent = signal('');
  protected readonly canRenew = canRenew;
  protected readonly renewDays: Record<string, number> = {};
  protected readonly requesting = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly reasons: Record<string, string> = {};
  protected agentQuery = '';

  protected readonly form = inject(NonNullableFormBuilder).group({
    agentId: ['', Validators.required],
    spaceIds: ['', Validators.required],
    purposes: ['', Validators.required],
    maxLevel: [1, [Validators.min(0), Validators.max(3)]],
    anonymization: 'PSEUDONYMIZED' as Anonymization,
    allowedModels: '',
    maxChunks: [8, [Validators.min(1), Validators.max(50)]],
    days: [90, [Validators.min(1), Validators.max(365)]],
  });

  constructor() {
    this.load();
  }

  protected search(): void {
    this.agent.set(this.agentQuery.trim());
    this.load();
  }

  protected show(status: GrantStatus | ''): void {
    this.status.set(status);
    this.load();
  }

  protected expiresSoon(g: Grant): boolean {
    return expiresSoon(g, new Date());
  }

  protected request(): void {
    const v = this.form.getRawValue();
    const expiresAt = new Date(Date.now() + v.days * 86_400_000).toISOString();
    this.api
      .request({
        agentId: v.agentId.trim(),
        spaceIds: parseIds(v.spaceIds),
        purposes: parseIds(v.purposes),
        maxLevel: v.maxLevel,
        anonymization: v.anonymization,
        allowedModels: parseIds(v.allowedModels),
        maxChunks: v.maxChunks,
        expiresAt,
      })
      .subscribe({
        next: (g) => {
          this.requesting.set(false);
          this.agentQuery = g.agentId;
          this.agent.set(g.agentId);
          this.status.set('PENDING');
          this.load();
        },
        error: (e) => this.error.set(problemMessage(e)),
      });
  }

  protected approve(g: Grant): void {
    this.act(this.api.approve(g.id));
  }

  protected reject(g: Grant): void {
    this.act(this.api.reject(g.id, this.reasons[g.id].trim()));
  }

  protected renew(g: Grant): void {
    const days = this.renewDays[g.id] ?? 90;
    this.act(this.api.renew(g.id, renewalExpiry(g, days, new Date())));
  }

  protected reinstate(g: Grant): void {
    this.act(this.api.reinstate(g.id));
  }

  protected suspend(g: Grant): void {
    this.act(this.api.suspend(g.id, this.reasons[g.id].trim()));
  }

  protected revoke(g: Grant): void {
    this.act(this.api.revoke(g.id, this.reasons[g.id].trim()));
  }

  private act(call: Observable<Grant>): void {
    this.busy.set(true);
    call.subscribe({
      next: () => {
        this.busy.set(false);
        this.load();
      },
      error: (e) => {
        this.error.set(problemMessage(e));
        this.busy.set(false);
      },
    });
  }

  private load(): void {
    const status = this.status();
    this.api.list({ agentId: this.agent() || undefined, status: status || undefined }).subscribe({
      next: (grants) => {
        this.grants.set(grants);
        this.error.set(null);
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
