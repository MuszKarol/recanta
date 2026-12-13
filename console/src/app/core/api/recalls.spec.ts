import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { RecallApi } from './recalls';

describe('RecallApi', () => {
  let api: RecallApi;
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
    api = TestBed.inject(RecallApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('filters the list by status', () => {
    api.list('MONITORING').subscribe();
    const req = http.expectOne('https://api.test/api/recalls?status=MONITORING');
    expect(req.request.method).toBe('GET');
    req.flush([]);
  });

  it('pages exposures with optional filters', () => {
    api.exposures('rcl_1', { minLevel: 'DELIVERED', type: null, page: 2, size: 25 }).subscribe();
    http
      .expectOne(
        'https://api.test/api/recalls/rcl_1/impact/exposures?page=2&size=25&minLevel=DELIVERED',
      )
      .flush({
        items: [],
        page: 2,
        size: 25,
        total: 0,
      });
  });

  it('sends the reason when closing', () => {
    api.close('rcl_1', 'Replacement published').subscribe();
    const req = http.expectOne('https://api.test/api/recalls/rcl_1/close');
    expect(req.request.method).toBe('POST');
    expect(req.request.body).toEqual({ reason: 'Replacement published' });
    req.flush({});
  });
});
