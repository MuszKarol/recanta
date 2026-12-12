import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type RunStatus =
  'QUEUED' | 'PROPOSED' | 'NOTHING_TO_CORRECT' | 'APPROVED' | 'REJECTED' | 'SKIPPED' | 'FAILED';

export type ItemOutcome =
  'UNCHANGED' | 'CHANGED' | 'NO_REPLACEMENT' | 'NO_CONTENT' | 'DENIED' | 'FAILED';

export interface RemediationRun {
  runId: string;
  recallId: string;
  status: RunStatus;
  replacementVersionId: string | null;
  spaceIds: string[];
  answers: number;
  changed: number;
  truncated: boolean;
  attempts: number;
  lastError: string | null;
  decidedBy: string | null;
  createdAt: string;
  proposedAt: string | null;
  decidedAt: string | null;
}

export interface RemediationItem {
  answerId: string;
  outcome: ItemOutcome;
  note: string | null;
  question: string | null;
  original: string | null;
  corrected: string | null;
  excluded: boolean;
}

export interface RunView {
  run: RemediationRun;
  items: RemediationItem[];
}

@Injectable({ providedIn: 'root' })
export class RemediationApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/steward/remediations`;

  forRecall(recallId: string): Observable<RemediationRun[]> {
    return this.http.get<RemediationRun[]>(this.base, {
      params: new HttpParams().set('recallId', recallId),
    });
  }

  /** Shows stored questions and answers; the steward service audits every call. */
  get(runId: string): Observable<RunView> {
    return this.http.get<RunView>(`${this.base}/${runId}`);
  }

  exclude(runId: string, answerId: string, excluded: boolean): Observable<void> {
    return this.http.patch<void>(`${this.base}/${runId}/items/${answerId}`, { excluded });
  }
}
