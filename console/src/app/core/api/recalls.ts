import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type RecallType = 'ERROR' | 'OUTDATED' | 'LEAK' | 'UNAUTHORIZED' | 'POISONED';
export type Severity = 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
export type RecallStatus =
  | 'OPENED'
  | 'ASSESSED'
  | 'APPROVED'
  | 'CONTAINED'
  | 'NOTIFYING'
  | 'MONITORING'
  | 'CLOSED'
  | 'CANCELLED';
export type ExposureLevel = 'RETRIEVED' | 'CITED' | 'DELIVERED' | 'PROPAGATED';
export type PartyType = 'AGENT' | 'USER' | 'EXTERNAL' | 'ARTIFACT' | 'DOCUMENT_VERSION';
export type ApprovalRole = 'STEWARD' | 'SPACE_OWNER' | 'DPO';

export const RECALL_TYPES: RecallType[] = ['ERROR', 'OUTDATED', 'LEAK', 'UNAUTHORIZED', 'POISONED'];
export const SEVERITIES: Severity[] = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL'];
export const EXPOSURE_LEVELS: ExposureLevel[] = ['RETRIEVED', 'CITED', 'DELIVERED', 'PROPAGATED'];

export interface RecallScope {
  versionIds: string[];
  documentIds: string[];
  spaceIds: string[];
  agentIds: string[];
  from: string | null;
  to: string | null;
}

export interface Approval {
  actorId: string;
  role: ApprovalRole;
  approvedAt: string;
}

export interface Recall {
  recallId: string;
  tenantId: string;
  type: RecallType;
  severity: Severity;
  reason: string;
  scope: RecallScope;
  replacementVersionId: string | null;
  openedBy: string;
  openedAt: string;
  awarenessAt: string;
  status: RecallStatus;
  impactId: string | null;
  impactHash: string | null;
  spaceIds: string[];
  approvals: Approval[];
  notificationsApprovedBy: string | null;
  closedBy: string | null;
  closeReason: string | null;
  updatedAt: string;
}

export interface OpenRecall {
  type: RecallType;
  severity: Severity;
  reason: string;
  scope: RecallScope;
  replacementVersionId: string | null;
  awarenessAt: string | null;
}

export interface ImpactTarget {
  spaceId: string;
  documentId: string;
  versionId: string;
  chunkIds: string[];
  /** 0 in the recall scope; n for versions derived from answers n hops away. Missing in older reports. */
  depth?: number;
  viaAnswerIds?: string[];
}

export interface ImpactSummary {
  agents: number;
  users: number;
  external: number;
  answers: number;
  citedAnswers: number;
  artifacts: number;
  requests: number;
  dataSubjects: number;
  dataCategories: string[];
  exposureCounts: Partial<Record<ExposureLevel, number>>;
  depthReached: number;
  truncated: boolean;
}

export interface Impact {
  impactId: string;
  hash: string;
  targets: ImpactTarget[];
  summary: ImpactSummary;
  computedAt: string;
}

export interface Exposure {
  type: PartyType;
  partyId: string;
  level: ExposureLevel;
  answerIds: string[];
  agentIds: string[];
  requests: number;
  firstAt: string;
  lastAt: string;
}

export interface ExposurePage {
  items: Exposure[];
  page: number;
  size: number;
  total: number;
}

export interface ExposureQuery {
  minLevel?: ExposureLevel | null;
  type?: PartyType | null;
  page: number;
  size: number;
}

export interface Revocation {
  revocationId: string;
  agentId: string;
  documentId: string;
  versionIds: string[];
  chunkIds: string[];
  issuedAt: string;
  ackDeadline: string;
  status: 'ISSUED' | 'OVERDUE' | 'ACKED';
  ackedAt: string | null;
  removedCount: number | null;
}

export interface RecallNotification {
  notificationId: string;
  recipientId: string;
  recipientType: string;
  level: ExposureLevel;
  answerIds: string[];
  channel: 'EMAIL' | 'SLACK' | 'TEAMS' | 'EXPORT';
  address: string | null;
  status: 'DRAFT' | 'QUEUED' | 'SENT' | 'READ' | 'EXPORTED' | 'FAILED';
  sentAt: string | null;
  readAt: string | null;
  remindedAt: string | null;
}

export interface MessagePreview {
  subject: string;
  body: string;
}

@Injectable({ providedIn: 'root' })
export class RecallApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/recalls`;

  list(status?: RecallStatus | null): Observable<Recall[]> {
    const params = status ? new HttpParams().set('status', status) : undefined;
    return this.http.get<Recall[]>(this.base, { params });
  }

  get(id: string): Observable<Recall> {
    return this.http.get<Recall>(`${this.base}/${id}`);
  }

  open(request: OpenRecall): Observable<Recall> {
    return this.http.post<Recall>(this.base, request);
  }

  impact(id: string): Observable<Impact> {
    return this.http.get<Impact>(`${this.base}/${id}/impact`);
  }

  exposures(id: string, query: ExposureQuery): Observable<ExposurePage> {
    let params = new HttpParams().set('page', query.page).set('size', query.size);
    if (query.minLevel) {
      params = params.set('minLevel', query.minLevel);
    }
    if (query.type) {
      params = params.set('type', query.type);
    }
    return this.http.get<ExposurePage>(`${this.base}/${id}/impact/exposures`, { params });
  }

  approve(id: string): Observable<Recall> {
    return this.http.post<Recall>(`${this.base}/${id}/approve`, null);
  }

  cancel(id: string, reason: string): Observable<Recall> {
    return this.http.post<Recall>(`${this.base}/${id}/cancel`, { reason });
  }

  revocations(id: string): Observable<Revocation[]> {
    return this.http.get<Revocation[]>(`${this.base}/${id}/revocations`);
  }

  notifications(id: string): Observable<RecallNotification[]> {
    return this.http.get<RecallNotification[]>(`${this.base}/${id}/notifications`);
  }

  sample(id: string): Observable<MessagePreview> {
    return this.http.get<MessagePreview>(`${this.base}/${id}/notifications/sample`);
  }

  approveNotifications(id: string): Observable<Recall> {
    return this.http.post<Recall>(`${this.base}/${id}/notifications/approve`, null);
  }

  close(id: string, reason: string): Observable<Recall> {
    return this.http.post<Recall>(`${this.base}/${id}/close`, { reason });
  }
}
