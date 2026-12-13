import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { PipelineApi } from './pipeline';

describe('PipelineApi', () => {
  let api: PipelineApi;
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
    api = TestBed.inject(PipelineApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('reads the timeline of a version', () => {
    api.get('ver_1').subscribe();
    http.expectOne('https://api.test/api/uploads/ver_1/pipeline').flush({});
  });

  it('lists runs by state', () => {
    api.runs('STALLED').subscribe();
    http.expectOne('https://api.test/api/pipeline/runs?limit=50&state=STALLED').flush([]);
  });
});
