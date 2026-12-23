import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { RemediationApi } from './remediations';

describe('RemediationApi', () => {
  let api: RemediationApi;
  let http: HttpTestingController;
  const base = 'https://api.test/api/steward/remediations';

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
    api = TestBed.inject(RemediationApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('finds the runs of a recall and reads one', () => {
    api.forRecall('rcl_1').subscribe();
    http.expectOne(`${base}?recallId=rcl_1`).flush([]);
    api.get('rmd_1').subscribe();
    http.expectOne(`${base}/rmd_1`).flush({ run: {}, items: [] });
  });

  it('patches whether a correction is left out', () => {
    api.exclude('rmd_1', 'ans_1', true).subscribe();
    const req = http.expectOne(`${base}/rmd_1/items/ans_1`);
    expect(req.request.method).toBe('PATCH');
    expect(req.request.body).toEqual({ excluded: true });
    req.flush(null);
  });
});
