import { DatePipe } from '@angular/common';
import { Component, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { forkJoin } from 'rxjs';
import { CatalogApi, KnowledgeSpace } from '../../core/api/catalog';
import { Connection, ConnectorApi, Source, SyncRun } from '../../core/api/connectors';
import { problemMessage } from '../../core/problem';
import { ErrorAlert } from '../../shared/error-alert';
import { StatusBadge } from '../../shared/status-badge';
import {
  INTERVALS,
  intervalLabel,
  runSummary,
  scopeHint,
  scopeLabel,
  scopeValid,
  stoppedBySystem,
} from './connector-rules';
import { LabelPipe } from '../../shared/label';

@Component({
  selector: 'rc-connectors',
  imports: [DatePipe, FormsModule, ErrorAlert, StatusBadge, LabelPipe],
  templateUrl: './connectors.html',
})
export class Connectors {
  private readonly api = inject(ConnectorApi);
  private readonly catalog = inject(CatalogApi);

  protected readonly sources = signal<Source[]>([]);
  protected readonly spaces = signal<KnowledgeSpace[]>([]);
  protected readonly connections = signal<Connection[]>([]);
  protected readonly runs = signal<Record<string, SyncRun[]>>({});
  protected readonly open = signal<string | null>(null);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly adding = signal(false);

  protected readonly intervals = INTERVALS;
  protected readonly intervalLabel = intervalLabel;
  protected readonly runSummary = runSummary;
  protected readonly stoppedBySystem = stoppedBySystem;

  protected draft = { spaceId: '', connection: '', name: '', scope: '', intervalMinutes: 60 };

  protected readonly spaceNames = computed(
    () => new Map(this.spaces().map((s) => [s.id, s.name] as const)),
  );

  constructor() {
    forkJoin({
      connections: this.api.connections(),
      spaces: this.catalog.spaces(),
    }).subscribe({
      next: ({ connections, spaces }) => {
        this.connections.set(connections);
        this.spaces.set(spaces);
        this.draft.connection = connections[0]?.name ?? '';
        this.draft.spaceId = spaces[0]?.id ?? '';
      },
      error: (e) => this.error.set(problemMessage(e)),
    });
    this.load();
  }

  protected kind(connection: string) {
    return this.connections().find((c) => c.name === connection)?.kind ?? 'S3';
  }

  protected scopeLabel(connection: string): string {
    return scopeLabel(this.kind(connection));
  }

  protected scopeHint(connection: string): string {
    return scopeHint(this.kind(connection));
  }

  protected draftValid(): boolean {
    const d = this.draft;
    return (
      d.spaceId !== '' &&
      d.connection !== '' &&
      d.name.trim() !== '' &&
      scopeValid(this.kind(d.connection), d.scope)
    );
  }

  protected scopeInvalid(): boolean {
    return (
      this.draft.scope !== '' && !scopeValid(this.kind(this.draft.connection), this.draft.scope)
    );
  }

  protected create(): void {
    const d = this.draft;
    this.busy.set(true);
    this.api
      .create(d.spaceId, {
        name: d.name.trim(),
        connection: d.connection,
        scope: d.scope.trim(),
        intervalMinutes: d.intervalMinutes,
      })
      .subscribe({
        next: () => {
          this.draft = { ...d, name: '', scope: '' };
          this.adding.set(false);
          this.done();
        },
        error: (e) => this.fail(e),
      });
  }

  protected syncNow(s: Source): void {
    this.busy.set(true);
    this.api.syncNow(s.id).subscribe({ next: () => this.done(), error: (e) => this.fail(e) });
  }

  protected setEnabled(s: Source, enabled: boolean): void {
    this.busy.set(true);
    this.api
      .setEnabled(s.id, enabled)
      .subscribe({ next: () => this.done(), error: (e) => this.fail(e) });
  }

  protected setInterval(s: Source, minutes: number): void {
    this.busy.set(true);
    this.api
      .setInterval(s.id, Number(minutes))
      .subscribe({ next: () => this.done(), error: (e) => this.fail(e) });
  }

  protected toggleRuns(s: Source): void {
    if (this.open() === s.id) {
      this.open.set(null);
      return;
    }
    this.open.set(s.id);
    this.api.runs(s.id).subscribe({
      next: (runs) => this.runs.update((all) => ({ ...all, [s.id]: runs })),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }

  private done(): void {
    this.busy.set(false);
    this.error.set(null);
    this.load();
  }

  private fail(e: unknown): void {
    this.busy.set(false);
    this.error.set(problemMessage(e));
  }

  private load(): void {
    this.api.list().subscribe({
      next: (sources) => this.sources.set(sources),
      error: (e) => this.error.set(problemMessage(e)),
    });
  }
}
