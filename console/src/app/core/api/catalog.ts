import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type Classification = 'PUBLIC' | 'INTERNAL' | 'CONFIDENTIAL' | 'RESTRICTED';
export const CLASSIFICATIONS: Classification[] = [
  'PUBLIC',
  'INTERNAL',
  'CONFIDENTIAL',
  'RESTRICTED',
];

export interface KnowledgeSpace {
  id: string;
  name: string;
  ownerId: string;
  defaultClassification: Classification;
  anonymizationProfile: string;
  retentionDays: number;
  reviewPolicy: { reviewRequired: boolean; autoApproveMax: Classification };
  frozen: boolean;
  createdAt: string;
}

export interface CreateSpace {
  name: string;
  defaultClassification: Classification;
  retentionDays: number;
  reviewRequired: boolean;
  autoApproveMax: Classification | null;
}

export interface KnowledgeDocument {
  id: string;
  spaceId: string;
  title: string;
  source: string;
  tags: string[];
  activeVersionId: string | null;
  createdAt: string;
}

export interface DocumentVersion {
  id: string;
  documentId: string;
  number: number;
  sha256: string;
  status: string;
  classification: Classification;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
  recallId: string | null;
  replacementVersionId: string | null;
}

export interface DocumentDetails {
  document: KnowledgeDocument;
  versions: DocumentVersion[];
}

export interface ReviewDecision {
  reviewerId: string;
  approved: boolean;
  comment: string | null;
  decidedAt: string;
}

export interface ReviewTask {
  id: string;
  spaceId: string;
  documentId: string;
  versionId: string;
  submittedBy: string;
  requiredApprovals: number;
  status: 'OPEN' | 'APPROVED' | 'REJECTED';
  decisions: ReviewDecision[];
  createdAt: string;
  dueAt: string;
}

export interface Upload {
  documentId: string;
  versionId: string;
  number: number;
  status: string;
  contentType: string;
  sha256: string;
  uploadedAt: string;
  error: string | null;
}

@Injectable({ providedIn: 'root' })
export class CatalogApi {
  private readonly http = inject(HttpClient);
  private readonly api = `${inject(APP_CONFIG).apiUrl}/api`;

  spaces(): Observable<KnowledgeSpace[]> {
    return this.http.get<KnowledgeSpace[]>(`${this.api}/spaces`);
  }

  space(id: string): Observable<KnowledgeSpace> {
    return this.http.get<KnowledgeSpace>(`${this.api}/spaces/${id}`);
  }

  createSpace(request: CreateSpace): Observable<KnowledgeSpace> {
    return this.http.post<KnowledgeSpace>(`${this.api}/spaces`, request);
  }

  setFrozen(id: string, frozen: boolean, reason: string): Observable<KnowledgeSpace> {
    return this.http.post<KnowledgeSpace>(
      `${this.api}/spaces/${id}/${frozen ? 'freeze' : 'unfreeze'}`,
      { reason },
    );
  }

  documents(spaceId: string, limit = 50, offset = 0): Observable<KnowledgeDocument[]> {
    const params = new HttpParams().set('limit', limit).set('offset', offset);
    return this.http.get<KnowledgeDocument[]>(`${this.api}/spaces/${spaceId}/documents`, {
      params,
    });
  }

  document(id: string): Observable<DocumentDetails> {
    return this.http.get<DocumentDetails>(`${this.api}/documents/${id}`);
  }

  withdraw(versionId: string, reason: string): Observable<DocumentVersion> {
    return this.http.post<DocumentVersion>(`${this.api}/versions/${versionId}/withdraw`, {
      reason,
    });
  }

  upload(spaceId: string, file: File, title: string): Observable<Upload> {
    return this.http.post<Upload>(`${this.api}/spaces/${spaceId}/documents`, form(file, title));
  }

  uploadVersion(documentId: string, file: File): Observable<Upload> {
    return this.http.post<Upload>(`${this.api}/documents/${documentId}/versions`, form(file, ''));
  }

  reviews(): Observable<ReviewTask[]> {
    return this.http.get<ReviewTask[]>(`${this.api}/reviews`);
  }

  approveReview(id: string, comment: string | null): Observable<ReviewTask> {
    return this.http.post<ReviewTask>(`${this.api}/reviews/${id}/approve`, {
      comment,
      classification: null,
    });
  }

  rejectReview(id: string, reason: string): Observable<ReviewTask> {
    return this.http.post<ReviewTask>(`${this.api}/reviews/${id}/reject`, { reason });
  }
}

function form(file: File, title: string): FormData {
  const data = new FormData();
  data.append('file', file);
  if (title) {
    data.append('title', title);
  }
  return data;
}
