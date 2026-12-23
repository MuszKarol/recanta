import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { AuditApi } from './audit';

describe('AuditApi', () => {
  let api: AuditApi;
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
    api = TestBed.inject(AuditApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('sends only the filters that are set', () => {
    api
      .events({ actorId: ' anna ', action: '', service: undefined, beforeSeq: 40, limit: 50 })
      .subscribe();
    http
      .expectOne('https://api.test/api/audit/events?actorId=anna&beforeSeq=40&limit=50')
      .flush({ entries: [], nextBeforeSeq: null });
  });

  it('verifies the chain', () => {
    api.verify().subscribe();
    expect(http.expectOne('https://api.test/api/audit/verify').request.method).toBe('GET');
  });
});
