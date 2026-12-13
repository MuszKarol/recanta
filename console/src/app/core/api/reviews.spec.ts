import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { ReviewsApi } from './reviews';

describe('ReviewsApi', () => {
  let api: ReviewsApi;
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
    api = TestBed.inject(ReviewsApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('lists the queue by status', () => {
    api.list('OPEN').subscribe();
    http.expectOne('https://api.test/api/reviews?status=OPEN').flush([]);
  });

  it('sends a reclassification with an approval and a reason with a rejection', () => {
    api.approve('rev_1', null, 2).subscribe();
    expect(http.expectOne('https://api.test/api/reviews/rev_1/approve').request.body).toEqual({
      comment: null,
      classification: 2,
    });
    api.reject('rev_1', 'outdated').subscribe();
    expect(http.expectOne('https://api.test/api/reviews/rev_1/reject').request.body).toEqual({
      reason: 'outdated',
    });
  });
});
