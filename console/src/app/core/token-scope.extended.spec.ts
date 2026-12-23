import { HttpClient, provideHttpClient, withInterceptorsFromDi } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideOAuthClient } from 'angular-oauth2-oidc';
import { resourceServer, underApi } from './token-scope';

const CONSOLE = 'https://console.recanta.test';

const foreign = [
  'https://api.recanta.test.evil.test/api/recalls',
  'https://api.recanta.testevil.test/api',
  'https://api.recanta.test:8443/api',
  'http://api.recanta.test/api',
  'https://evil.test/https://api.recanta.test/api',
  'https://api.recanta.test@evil.test/api',
  'https://user:pass@api.recanta.test/api',
  'https://user@api.recanta.test/api',
  '//evil.test/api',
  '//api.recanta.test.evil.test/api',
  'wss://api.recanta.test/api',
  'ftp://api.recanta.test/api',
  'javascript:alert(1)',
  'data:text/plain,hi',
  'blob:https://api.recanta.test/1',
  'file:///etc/passwd',
  'https://xn--api-recanta-test.evil.test/api',
  'https://api.recanta.test./api',
  'https://evil.test/?u=https://api.recanta.test',
  'https://evil.test/#https://api.recanta.test',
  'http://[::1]/api',
  'https://127.0.0.1/api',
  '/api/recalls',
  'api/recalls',
];

const own = [
  'https://api.recanta.test',
  'https://api.recanta.test/',
  'https://api.recanta.test/api/recalls',
  'https://API.RECANTA.TEST/api/recalls',
  'https://api.recanta.test:443/api',
  'https://api.recanta.test/api/recalls?status=OPEN#x',
  'https://api.recanta.test/api/a/../b',
  'https://api%2erecanta%2etest/api',
];

describe('underApi (extended)', () => {
  const matches = underApi('https://api.recanta.test', CONSOLE);

  it.each(foreign)('never matches %s', (url) => {
    expect(matches(url)).toBe(false);
  });

  it.each(own)('matches %s', (url) => {
    expect(matches(url)).toBe(true);
  });

  describe('with a path prefix', () => {
    const prefixed = underApi('https://gw.recanta.test/recanta/', CONSOLE);

    it.each([
      ['https://gw.recanta.test/recanta/api/recalls', true],
      ['https://gw.recanta.test/recanta', false],
      ['https://gw.recanta.test/recantaevil/api', false],
      ['https://gw.recanta.test/other/api', false],
      ['https://gw.recanta.test/recanta/../other/api', false],
      ['https://gw.recanta.test/RECANTA/api', true],
    ])('%s -> %s', (url, expected) => {
      expect(prefixed(url)).toBe(expected);
    });
  });

  describe('with a same-origin API', () => {
    const sameOrigin = underApi('', CONSOLE);

    it.each([
      ['/api/recalls', true],
      ['api/recalls', true],
      [`${CONSOLE}/api/recalls`, true],
      ['https://evil.test/api/recalls', false],
      ['//evil.test/api/recalls', false],
      ['https://console.recanta.test.evil.test/api', false],
      ['http://console.recanta.test/api', false],
    ])('%s -> %s', (url, expected) => {
      expect(sameOrigin(url)).toBe(expected);
    });
  });

  it('never throws on malformed input', () => {
    for (const url of ['http://', 'https://[', '::', '\u0000', 'http://a b', '%', 'https://%zz/']) {
      expect(() => matches(url)).not.toThrow();
    }
  });
});

describe('access token interceptor (extended)', () => {
  let http: HttpClient;
  let backend: HttpTestingController;

  beforeEach(() => {
    sessionStorage.setItem('access_token', 'secret-token');
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptorsFromDi()),
        provideHttpClientTesting(),
        provideOAuthClient({ resourceServer: resourceServer('https://api.recanta.test') }),
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    backend.verify();
    sessionStorage.clear();
  });

  it.each(own)('sends the token to %s', (url) => {
    http.get(url).subscribe();
    const request = backend.expectOne(() => true);
    expect(request.request.headers.get('Authorization')).toBe('Bearer secret-token');
    request.flush({});
  });

  it.each(foreign.filter((url) => !url.startsWith('javascript:') && !url.startsWith('data:')))(
    'never sends the token to %s',
    (url) => {
      http.get(url).subscribe({ error: () => undefined });
      const request = backend.expectOne(() => true);
      expect(request.request.headers.has('Authorization')).toBe(false);
      request.flush({});
    },
  );
});
