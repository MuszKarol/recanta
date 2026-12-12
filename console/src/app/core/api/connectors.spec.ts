import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { APP_CONFIG } from '../config';
import { ConnectorApi } from './connectors';

describe('ConnectorApi', () => {
  let api: ConnectorApi;
  let http: HttpTestingController;
  const base = 'https://api.test/api';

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
    api = TestBed.inject(ConnectorApi);
    http = TestBed.inject(HttpTestingController);
  });

  afterEach(() => http.verify());

  it('creates a source in a space', () => {
    const source = {
      name: 'Policies',
      connection: 'localshare',
      scope: 'hr/',
      intervalMinutes: 60,
    };
    api.create('spc_1', source).subscribe();
    const post = http.expectOne(`${base}/spaces/spc_1/connectors`);
    expect(post.request.method).toBe('POST');
    expect(post.request.body).toEqual(source);
  });

  it('patches only the changed setting', () => {
    api.setEnabled('src_1', false).subscribe();
    const patch = http.expectOne(`${base}/connectors/src_1`);
    expect(patch.request.method).toBe('PATCH');
    expect(patch.request.body).toEqual({ enabled: false });
    api.setInterval('src_1', 120).subscribe();
    expect(http.expectOne(`${base}/connectors/src_1`).request.body).toEqual({
      intervalMinutes: 120,
    });
  });

  it('requests a sync and reads recent runs', () => {
    api.syncNow('src_1').subscribe();
    expect(http.expectOne(`${base}/connectors/src_1/sync`).request.method).toBe('POST');
    api.runs('src_1').subscribe();
    http.expectOne(`${base}/connectors/src_1/runs?limit=10`).flush([]);
  });
});
