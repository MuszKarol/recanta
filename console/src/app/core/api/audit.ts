import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export interface AuditEntry {
  seq: number;
  eventId: string;
  occurredAt: string;
  recordedAt: string;
  service: string;
  actorType: string;
  actorId: string;
  action: string;
  resourceType: string;
  resourceId: string;
  decision: string | null;
  traceId: string | null;
  attributes: Record<string, string>;
  hash: string;
}

export interface AuditPage {
  entries: AuditEntry[];
  nextBeforeSeq: number | null;
}

export interface AuditFilter {
  actorId?: string;
  action?: string;
  resourceType?: string;
  resourceId?: string;
  service?: string;
  beforeSeq?: number;
  limit?: number;
}

export interface AuditCheck {
  tenantId: string;
  checked: number;
  firstBrokenSeq: number | null;
  anchorsChecked: number;
  firstMismatchedAnchorSeq: number | null;
  lastHash: string;
}

@Injectable({ providedIn: 'root' })
export class AuditApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/audit`;

  events(filter: AuditFilter): Observable<AuditPage> {
    let params = new HttpParams();
    for (const [key, value] of Object.entries(filter)) {
      if (value !== undefined && value !== null && `${value}`.trim() !== '') {
        params = params.set(key, `${value}`.trim());
      }
    }
    return this.http.get<AuditPage>(`${this.base}/events`, { params });
  }

  verify(): Observable<AuditCheck> {
    return this.http.get<AuditCheck>(`${this.base}/verify`);
  }
}
