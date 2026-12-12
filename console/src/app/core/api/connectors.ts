import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type ConnectorKind = 'S3' | 'CONFLUENCE';
export type RunStatus = 'SUCCEEDED' | 'PARTIAL' | 'FAILED';

export interface Connection {
  name: string;
  kind: ConnectorKind;
}

export interface Source {
  id: string;
  tenantId: string;
  spaceId: string;
  name: string;
  connection: string;
  kind: ConnectorKind;
  scope: string;
  ownerId: string;
  intervalMinutes: number;
  enabled: boolean;
  nextSyncAt: string;
  lastRunAt: string | null;
  lastStatus: RunStatus | null;
  lastError: string | null;
  createdAt: string;
}

export interface SyncRun {
  id: string;
  sourceId: string;
  startedAt: string;
  finishedAt: string;
  status: RunStatus;
  created: number;
  updated: number;
  unchanged: number;
  skipped: number;
  removed: number;
  failed: number;
  truncated: boolean;
  error: string | null;
  failures: string[];
}

export interface NewSource {
  name: string;
  connection: string;
  scope: string;
  intervalMinutes: number;
}

@Injectable({ providedIn: 'root' })
export class ConnectorApi {
  private readonly http = inject(HttpClient);
  private readonly api = `${inject(APP_CONFIG).apiUrl}/api`;

  connections(): Observable<Connection[]> {
    return this.http.get<Connection[]>(`${this.api}/connectors/connections`);
  }

  list(): Observable<Source[]> {
    return this.http.get<Source[]>(`${this.api}/connectors`);
  }

  create(spaceId: string, source: NewSource): Observable<Source> {
    return this.http.post<Source>(`${this.api}/spaces/${spaceId}/connectors`, source);
  }

  setEnabled(id: string, enabled: boolean): Observable<Source> {
    return this.http.patch<Source>(`${this.api}/connectors/${id}`, { enabled });
  }

  setInterval(id: string, intervalMinutes: number): Observable<Source> {
    return this.http.patch<Source>(`${this.api}/connectors/${id}`, { intervalMinutes });
  }

  syncNow(id: string): Observable<Source> {
    return this.http.post<Source>(`${this.api}/connectors/${id}/sync`, null);
  }

  runs(id: string, limit = 10): Observable<SyncRun[]> {
    return this.http.get<SyncRun[]>(`${this.api}/connectors/${id}/runs`, {
      params: new HttpParams().set('limit', limit),
    });
  }
}
