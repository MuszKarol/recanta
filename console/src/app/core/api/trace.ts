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

export type TraceLookup = 'documents' | 'subjects' | 'requests';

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

  verify(): Observable<ChainCheck> {
    return this.http.get<ChainCheck>(`${this.base}/verify`);
  }
}
