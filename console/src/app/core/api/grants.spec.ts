import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { GrantApi } from './grants';

describe('GrantApi', () => {
  let api: GrantApi;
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
    api = TestBed.inject(GrantApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists by status without an agent and by agent without a status', () => {
    api.list({ status: 'PENDING' }).subscribe();
    http.expectOne('https://api.test/api/grants?limit=100&status=PENDING').flush([]);
    api.list({ agentId: 'support-bot' }, 20).subscribe();
    http.expectOne('https://api.test/api/grants?limit=20&agentId=support-bot').flush([]);
  });

  it('sends the reason of a rejection and the new expiry of a renewal', () => {
    api.reject('grt_1', 'too broad').subscribe();
    expect(http.expectOne('https://api.test/api/grants/grt_1/reject').request.body).toEqual({
      reason: 'too broad',
    });
    api.renew('grt_1', '2027-03-01T00:00:00.000Z').subscribe();
    expect(http.expectOne('https://api.test/api/grants/grt_1/renew').request.body).toEqual({
      expiresAt: '2027-03-01T00:00:00.000Z',
    });
  });
});
