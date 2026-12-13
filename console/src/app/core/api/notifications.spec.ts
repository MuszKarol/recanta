import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { NotificationTemplateApi } from './notifications';

describe('NotificationTemplateApi', () => {
  let api: NotificationTemplateApi;
  let http: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        {
          provide: APP_CONFIG,
          useValue: { apiUrl: 'https://api.test', issuer: '', clientId: '', scope: '' },
        },
      ],
    });
    api = TestBed.inject(NotificationTemplateApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('drafts and approves templates', () => {
    api.draft('LEAK', 'Recall {{recallId}}', 'Read: {{readLink}}').subscribe();
    expect(http.expectOne('https://api.test/api/notification-templates').request.body).toEqual({
      recallType: 'LEAK',
      subject: 'Recall {{recallId}}',
      body: 'Read: {{readLink}}',
    });
    api.approve('tpl_1').subscribe();
    expect(
      http.expectOne('https://api.test/api/notification-templates/tpl_1/approve').request.method,
    ).toBe('POST');
  });

  it('previews a draft with sample values', () => {
    api.preview('ERROR', 'tpl_1', { recallId: 'rcl_1' }).subscribe();
    expect(
      http.expectOne('https://api.test/api/notification-templates/preview').request.body,
    ).toEqual({ recallType: 'ERROR', templateId: 'tpl_1', values: { recallId: 'rcl_1' } });
  });
});
