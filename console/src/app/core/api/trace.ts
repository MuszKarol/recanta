import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export interface UsageRecord {
  eventId: string;
  occurredAt: string;
  type: string;
  requestId: string;
  subjectId: string;
  actorId: string | null;
  clientId: string | null;
  purpose: string | null;
  channel: string;
  toolName: string;
  spaceId: string | null;
  documentId: string | null;
  versionId: string | null;
  chunkId: string | null;
  rank: number | null;
  denialReason: string | null;
}

export interface ChainedRecord {
  record: UsageRecord;
  seq: number;
  prevHash: string;
  hash: string;
}

export interface ChainCheck {
  tenantId: string;
  checked: number;
  firstBrokenSeq: number | null;
  lastHash: string;
}

export interface AgentUsage {
  agentId: string;
  requests: number;
  retrieved: number;
  cited: number;
}

export interface DocumentUsage {
  spaceId: string | null;
  documentId: string;
  retrieved: number;
  cited: number;
}

export interface UsageStats {
  from: string;
  to: string;
  byType: Record<string, number>;
  agents: AgentUsage[];
  documents: DocumentUsage[];
}

export type TraceLookup = 'documents' | 'subjects' | 'requests' | 'agents';

@Injectable({ providedIn: 'root' })
export class TraceApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/trace`;

  lookup(kind: TraceLookup, id: string): Observable<ChainedRecord[]> {
    const path =
      kind === 'requests'
        ? `requests/${encodeURIComponent(id)}`
        : `${kind}/${encodeURIComponent(id)}/usage`;
    return this.http.get<ChainedRecord[]>(`${this.base}/${path}`);
  }

  /** Usage in the caller's spaces; the server defaults to the last 7 days. */
  stats(from?: string, to?: string): Observable<UsageStats> {
    const params: Record<string, string> = {};
    if (from) params['from'] = from;
    if (to) params['to'] = to;
    return this.http.get<UsageStats>(`${this.base}/stats`, { params });
  }

  verify(): Observable<ChainCheck> {
    return this.http.get<ChainCheck>(`${this.base}/verify`);
  }
}
