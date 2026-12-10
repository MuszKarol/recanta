import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type GrantStatus = 'PENDING' | 'ACTIVE' | 'SUSPENDED' | 'REVOKED';
export type Anonymization = 'PSEUDONYMIZED' | 'MASKED';

export interface Grant {
  id: string;
  agentId: string;
  spaceIds: string[];
  purposes: string[];
  maxLevel: number;
  anonymization: Anonymization;
  allowedModels: string[];
  maxChunks: number;
  expiresAt: string;
  status: GrantStatus;
  requestedBy: string;
  approvals: string[];
  statusReason: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateGrant {
  agentId: string;
  spaceIds: string[];
  purposes: string[];
  maxLevel: number;
  anonymization: Anonymization;
  allowedModels: string[];
  maxChunks: number;
  expiresAt: string;
}

@Injectable({ providedIn: 'root' })
export class GrantApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/grants`;

  forAgent(agentId: string): Observable<Grant[]> {
    return this.http.get<Grant[]>(this.base, { params: new HttpParams().set('agentId', agentId) });
  }

  request(grant: CreateGrant): Observable<Grant> {
    return this.http.post<Grant>(this.base, grant);
  }

  approve(id: string): Observable<Grant> {
    return this.http.post<Grant>(`${this.base}/${id}/approve`, null);
  }

  reinstate(id: string): Observable<Grant> {
    return this.http.post<Grant>(`${this.base}/${id}/reinstate`, null);
  }

  suspend(id: string, reason: string): Observable<Grant> {
    return this.http.post<Grant>(`${this.base}/${id}/suspend`, { reason });
  }

  revoke(id: string, reason: string): Observable<Grant> {
    return this.http.post<Grant>(`${this.base}/${id}/revoke`, { reason });
  }
}
