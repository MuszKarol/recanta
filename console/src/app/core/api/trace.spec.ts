import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { TraceApi } from './trace';

describe('TraceApi', () => {
  let api: TraceApi;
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
    api = TestBed.inject(TraceApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('looks up agents and requests by their own paths', () => {
    api.lookup('agents', 'support-bot').subscribe();
    http.expectOne('https://api.test/api/trace/agents/support-bot/usage').flush([]);
    api.lookup('requests', 'req_1').subscribe();
    http.expectOne('https://api.test/api/trace/requests/req_1').flush([]);
  });

  it('asks for stats with an optional period', () => {
    api.stats().subscribe();
    http.expectOne('https://api.test/api/trace/stats').flush({});
    api.stats('2026-11-01T00:00:00Z').subscribe();
    http
      .expectOne(
        (r) =>
          r.url === 'https://api.test/api/trace/stats' &&
          r.params.get('from') === '2026-11-01T00:00:00Z',
      )
      .flush({});
  });
});
