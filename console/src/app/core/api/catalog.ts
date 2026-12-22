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

/** The steward agent's second PII pass and metadata suggestions for one version. */
export interface VersionScreening {
  tenantId: string;
  versionId: string;
  screened: boolean;
  note: string | null;
  residualPii: Record<string, number>;
  summary: string | null;
  keywords: string[];
  language: string | null;
  suggestedClassification: Classification | null;
  screenedAt: string;
}

/** Quality score and duplicates found by cleaning-service for one version. */
export interface VersionCleaning {
  tenantId: string;
  versionId: string;
  qualityScore: number;
  qualityIssues: string[];
  duplicateOf: string | null;
  exactDuplicate: boolean;
  cleanedAt: string;
}

export interface DocumentDetails {
  document: KnowledgeDocument;
  spaceName: string;
  versions: DocumentVersion[];
  screenings: VersionScreening[];
  cleanings: VersionCleaning[];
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
}

function form(file: File, title: string): FormData {
  const data = new FormData();
  data.append('file', file);
  if (title) {
    data.append('title', title);
  }
  return data;
}
