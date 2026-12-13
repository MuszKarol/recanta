import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { APP_CONFIG } from '../config';

export type RecallType = 'ERROR' | 'OUTDATED' | 'LEAK' | 'UNAUTHORIZED' | 'POISONED';
export type TemplateStatus = 'DRAFT' | 'APPROVED' | 'RETIRED';

export const RECALL_TYPES: RecallType[] = ['ERROR', 'OUTDATED', 'LEAK', 'UNAUTHORIZED', 'POISONED'];

export interface NotificationTemplate {
  templateId: string;
  recallType: RecallType;
  version: number;
  subject: string;
  body: string;
  status: TemplateStatus;
  authorId: string;
  createdAt: string;
  approverId: string | null;
  approvedAt: string | null;
}

export interface RenderedMessage {
  subject: string;
  body: string;
  readLink: string;
}

@Injectable({ providedIn: 'root' })
export class NotificationTemplateApi {
  private readonly http = inject(HttpClient);
  private readonly base = `${inject(APP_CONFIG).apiUrl}/api/notification-templates`;

  list(): Observable<NotificationTemplate[]> {
    return this.http.get<NotificationTemplate[]>(this.base);
  }

  draft(recallType: RecallType, subject: string, body: string): Observable<NotificationTemplate> {
    return this.http.post<NotificationTemplate>(this.base, { recallType, subject, body });
  }

  /** Four eyes: notification-service refuses an approval by the author. */
  approve(templateId: string): Observable<NotificationTemplate> {
    return this.http.post<NotificationTemplate>(`${this.base}/${templateId}/approve`, null);
  }

  /** Renders a draft, or the approved text when no id is given, with the values a recall would send. */
  preview(
    recallType: RecallType,
    templateId: string | null,
    values: Record<string, string>,
  ): Observable<RenderedMessage> {
    return this.http.post<RenderedMessage>(`${this.base}/preview`, {
      recallType,
      templateId,
      values,
    });
  }
}
