import { ConnectorKind, Source, SyncRun } from '../../core/api/connectors';

/** Mirrors the server checks in S3Connector and ConfluenceConnector. */
const SCOPES: Record<ConnectorKind, { pattern: RegExp; label: string; hint: string }> = {
  S3: {
    pattern: /^[A-Za-z0-9!_.*'() /-]{0,512}$/,
    label: 'Key prefix',
    hint: 'Empty mirrors the whole bucket, for example policies/',
  },
  CONFLUENCE: {
    pattern: /^~?[A-Za-z0-9_-]{1,255}$/,
    label: 'Space key',
    hint: 'For example HR',
  },
};

export const INTERVALS = [15, 60, 360, 1440];

export function scopeLabel(kind: ConnectorKind): string {
  return SCOPES[kind].label;
}

export function scopeHint(kind: ConnectorKind): string {
  return SCOPES[kind].hint;
}

export function scopeValid(kind: ConnectorKind, scope: string): boolean {
  const value = scope.trim();
  if (kind === 'S3' && (value.startsWith('/') || value.includes('..'))) {
    return false;
  }
  return SCOPES[kind].pattern.test(value);
}

export function intervalLabel(minutes: number): string {
  if (minutes % 1440 === 0) {
    return `${minutes / 1440} d`;
  }
  return minutes % 60 === 0 ? `${minutes / 60} h` : `${minutes} min`;
}

/** Short outcome of a run, for example "2 new, 1 changed, 1 failed". */
export function runSummary(run: SyncRun): string {
  const parts: [number, string][] = [
    [run.created, 'new'],
    [run.updated, 'changed'],
    [run.removed, 'removed'],
    [run.skipped, 'skipped'],
    [run.failed, 'failed'],
  ];
  const shown = parts.filter(([n]) => n > 0).map(([n, label]) => `${n} ${label}`);
  if (shown.length === 0) {
    return run.unchanged > 0 ? 'no changes' : 'nothing found';
  }
  return shown.join(', ') + (run.truncated ? ', more left' : '');
}

/** Sources stopped by the server (owner lost access, connection withdrawn) carry the reason. */
export function stoppedBySystem(source: Source): boolean {
  return !source.enabled && source.lastError !== null;
}
