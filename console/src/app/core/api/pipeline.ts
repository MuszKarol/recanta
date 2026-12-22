import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type Stage =
  | 'UPLOADED'
  | 'EXTRACTED'
  | 'CLEANED'
  | 'PII_PROCESSED'
  | 'IN_REVIEW'
  | 'APPROVED'
  | 'INDEXED'
  | 'PUBLISHED'
  | 'REJECTED'
  | 'FAILED';
export type RunState = 'RUNNING' | 'STALLED' | 'PUBLISHED' | 'REJECTED' | 'FAILED' | 'ABANDONED';

export const RUN_STATES: RunState[] = [
  'STALLED',
  'RUNNING',
  'PUBLISHED',
  'REJECTED',
  'FAILED',
  'ABANDONED',
];

export interface StageReached {
  stage: Stage;
  at: string;
  detail: string | null;
}

export interface PipelineRun {
  versionId: string;
  tenantId: string;
  documentId: string;
  state: RunState;
  stage: Stage;
  reviewId: string | null;
  startedAt: string;
  updatedAt: string;
  stalledSince: string | null;
  finishedAt: string | null;
  steps: StageReached[];
}

/** A run in a list, without steps but with the title of its document. */
export interface ListedRun extends PipelineRun {
  title: string;
  number: number;
}

@Injectable({ providedIn: 'root' })
export class PipelineApi {
  private readonly http = inject(HttpClient);
  private readonly api = `${inject(APP_CONFIG).apiUrl}/api`;

  get(versionId: string): Observable<PipelineRun> {
    return this.http.get<PipelineRun>(`${this.api}/uploads/${versionId}/pipeline`);
  }

  runs(state?: RunState, limit = 50): Observable<ListedRun[]> {
    let params = new HttpParams().set('limit', limit);
    if (state) {
      params = params.set('state', state);
    }
    return this.http.get<ListedRun[]>(`${this.api}/pipeline/runs`, { params });
  }
}
