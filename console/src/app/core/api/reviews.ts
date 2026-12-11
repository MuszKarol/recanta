import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type ReviewKind = 'DOCUMENT_VERSION' | 'GRANT' | 'RECALL' | 'REMEDIATION';
export type ReviewStatus = 'OPEN' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN';
export const REVIEW_STATUSES: ReviewStatus[] = ['OPEN', 'APPROVED', 'REJECTED', 'WITHDRAWN'];

export interface ReviewDecision {
  reviewerId: string;
  approve: boolean;
  comment: string | null;
  classification: number | null;
  state: 'PENDING' | 'ACCEPTED' | 'REFUSED';
  refusedReason: string | null;
  decidedAt: string;
}

export interface ReviewItem {
  id: string;
  kind: ReviewKind;
  subjectId: string;
  title: string;
  spaceIds: string[];
  submittedBy: string;
  requiredApprovals: number;
  eligibleRoles: string[];
  details: Record<string, string>;
  status: ReviewStatus;
  approvedBy: string[];
  rejectedBy: string | null;
  decisions: ReviewDecision[];
  requestedAt: string;
  dueAt: string | null;
  overdue: boolean;
  myRoles: string[];
  canDecide: boolean;
}

/** One queue for document versions, grants and recalls; the owning service applies each decision. */
@Injectable({ providedIn: 'root' })
export class ReviewsApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/reviews`;

  list(status: ReviewStatus): Observable<ReviewItem[]> {
    return this.http.get<ReviewItem[]>(this.base, {
      params: new HttpParams().set('status', status),
    });
  }

  approve(
    id: string,
    comment: string | null,
    classification: number | null,
  ): Observable<ReviewItem> {
    return this.http.post<ReviewItem>(`${this.base}/${id}/approve`, { comment, classification });
  }

  reject(id: string, reason: string): Observable<ReviewItem> {
    return this.http.post<ReviewItem>(`${this.base}/${id}/reject`, { reason });
  }
}
