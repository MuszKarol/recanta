import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { BreachReportApi } from './breach-reports';

describe('BreachReportApi', () => {
  let api: BreachReportApi;
  let http: HttpTestingController;
  const base = 'https://api.test/api/breach-reports';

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
    api = TestBed.inject(BreachReportApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists reports by status', () => {
    api.list('DRAFT').subscribe();
    http.expectOne(`${base}?limit=50&status=DRAFT`).flush([]);
  });

  it('puts the assessment and posts the decision', () => {
    const input = {
      risk: 'HIGH' as const,
      consequences: 'Identity theft',
      measuresProposed: 'Recall and notify',
      dpoContact: 'dpo@example.com',
      delayReason: null,
    };
    api.assess('brp_1', input).subscribe();
    const put = http.expectOne(`${base}/brp_1/assessment`);
    expect(put.request.method).toBe('PUT');
    expect(put.request.body).toEqual(input);
    api.decide('brp_1', 'NOTIFY', 'High risk to data subjects').subscribe();
    expect(http.expectOne(`${base}/brp_1/decision`).request.body).toEqual({
      decision: 'NOTIFY',
      justification: 'High risk to data subjects',
    });
  });

  it('downloads an export as a blob', () => {
    api.download('brp_1', 'bex_1').subscribe();
    expect(http.expectOne(`${base}/brp_1/exports/bex_1`).request.responseType).toBe('blob');
  });
});
