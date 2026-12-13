import { HttpClient, HttpParams, HttpResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type ReportStatus = 'PENDING' | 'NOT_APPLICABLE' | 'DRAFT' | 'DECIDED';
export type BreachRisk = 'NONE' | 'RISK' | 'HIGH';
export type BreachDecision = 'NOTIFY' | 'NO_NOTIFICATION';
export type ExportFormat = 'DOCX' | 'PDF' | 'EVIDENCE';

export const REPORT_STATUSES: ReportStatus[] = ['DRAFT', 'PENDING', 'DECIDED', 'NOT_APPLICABLE'];
export const BREACH_RISKS: BreachRisk[] = ['NONE', 'RISK', 'HIGH'];
export const EXPORT_FORMATS: ExportFormat[] = ['DOCX', 'PDF', 'EVIDENCE'];

export interface Decision {
  decision: BreachDecision;
  justification: string;
  decidedBy: string;
  decidedAt: string;
  late: boolean;
}

export interface BreachReport {
  reportId: string;
  recallId: string;
  status: ReportStatus;
  awarenessAt: string | null;
  deadline: string | null;
  version: number;
  risk: BreachRisk | null;
  decision: Decision | null;
  note: string | null;
  attempts: number;
  nextAttemptAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface Facts {
  recallId: string;
  recallType: string;
  severity: string;
  reason: string;
  recallStatus: string;
  openedAt: string;
  awarenessAt: string;
  deadline: string;
  impactId: string;
  impactHash: string;
  dataSubjects: number;
  dataCategories: string[];
  records: number;
  agents: number;
  users: number;
  external: number;
  answers: number;
  citedAnswers: number;
  truncated: boolean;
  dpoContact: string;
  measures: { at: string; description: string }[];
}

export interface Assessment {
  risk: BreachRisk;
  consequences: string;
  measuresProposed: string;
  dpoContact: string;
  delayReason: string | null;
  assessedBy: string;
  assessedAt: string;
}

export interface ReportVersion {
  version: number;
  facts: Facts;
  assessment: Assessment | null;
  hash: string;
  createdBy: string;
  createdAt: string;
}

export interface VersionInfo {
  version: number;
  hash: string;
  risk: BreachRisk | null;
  createdBy: string;
  createdAt: string;
}

export interface ExportRecord {
  exportId: string;
  reportId: string;
  version: number;
  format: ExportFormat;
  sha256: string;
  sizeBytes: number;
  createdBy: string;
  createdAt: string;
}

export interface ReportView {
  report: BreachReport;
  hoursLeft: number | null;
  current: ReportVersion | null;
  versions: VersionInfo[];
  exports: ExportRecord[];
}

export interface AssessmentInput {
  risk: BreachRisk;
  consequences: string;
  measuresProposed: string;
  dpoContact: string;
  delayReason: string | null;
}

export interface DataSubjects {
  reportId: string;
  impactId: string;
  tokens: string[];
}

@Injectable({ providedIn: 'root' })
export class BreachReportApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/breach-reports`;

  list(status?: ReportStatus, limit = 50): Observable<ReportView[]> {
    let params = new HttpParams().set('limit', limit);
    if (status) {
      params = params.set('status', status);
    }
    return this.http.get<ReportView[]>(this.base, { params });
  }

  get(reportId: string): Observable<ReportView> {
    return this.http.get<ReportView>(`${this.base}/${reportId}`);
  }

  /** Re-reads the recall's reach into a new version of the facts. */
  refresh(reportId: string): Observable<ReportView> {
    return this.http.post<ReportView>(`${this.base}/${reportId}/refresh`, null);
  }

  assess(reportId: string, input: AssessmentInput): Observable<ReportView> {
    return this.http.put<ReportView>(`${this.base}/${reportId}/assessment`, input);
  }

  decide(
    reportId: string,
    decision: BreachDecision,
    justification: string,
  ): Observable<ReportView> {
    return this.http.post<ReportView>(`${this.base}/${reportId}/decision`, {
      decision,
      justification,
    });
  }

  dataSubjects(reportId: string): Observable<DataSubjects> {
    return this.http.get<DataSubjects>(`${this.base}/${reportId}/data-subjects`);
  }

  export(reportId: string, format: ExportFormat): Observable<ExportRecord> {
    return this.http.post<ExportRecord>(`${this.base}/${reportId}/exports`, { format });
  }

  download(reportId: string, exportId: string): Observable<HttpResponse<Blob>> {
    return this.http.get(`${this.base}/${reportId}/exports/${exportId}`, {
      observe: 'response',
      responseType: 'blob',
    });
  }
}
