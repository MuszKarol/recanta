import { Page, Request, Route, test as base } from '@playwright/test';
import { createHash, generateKeyPairSync, sign } from 'node:crypto';

export const API = 'http://api.test';
const ISSUER = 'http://idp.test/realms/recanta';
const CLIENT_ID = 'console';

const keys = generateKeyPairSync('rsa', { modulusLength: 2048 });
const jwk = { ...keys.publicKey.export({ format: 'jwk' }), kid: 'e2e', alg: 'RS256', use: 'sig' };

const b64url = (data: Buffer | string) => Buffer.from(data).toString('base64url');

function jwt(claims: Record<string, unknown>): string {
  const head = b64url(JSON.stringify({ alg: 'RS256', typ: 'JWT', kid: 'e2e' }));
  const body = b64url(JSON.stringify(claims));
  const signature = sign('RSA-SHA256', Buffer.from(`${head}.${body}`), keys.privateKey);
  return `${head}.${body}.${b64url(signature)}`;
}

const cors = {
  'access-control-allow-origin': '*',
  'access-control-allow-headers': '*',
  'access-control-allow-methods': '*',
};

function json(route: Route, body: unknown, status = 200): Promise<void> {
  return route.fulfill({
    status,
    headers: { ...cors, 'content-type': 'application/json' },
    body: JSON.stringify(body),
  });
}

/** Answers the console's OIDC code flow for one signed-in user. */
async function fakeIdentityProvider(
  page: Page,
  user: { sub: string; name: string },
  scopes: string,
  now: Date | null,
): Promise<void> {
  let nonce = '';
  await page.route('**/config.json', (route) =>
    json(route, {
      apiUrl: API,
      issuer: ISSUER,
      clientId: CLIENT_ID,
      scope: 'openid profile email',
    }),
  );
  await page.route(`${ISSUER}/**`, async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname.replace(new URL(ISSUER).pathname, '');
    if (route.request().method() === 'OPTIONS') {
      return route.fulfill({ status: 204, headers: cors });
    }
    switch (path) {
      case '/.well-known/openid-configuration':
        return json(route, {
          issuer: ISSUER,
          authorization_endpoint: `${ISSUER}/protocol/openid-connect/auth`,
          token_endpoint: `${ISSUER}/protocol/openid-connect/token`,
          jwks_uri: `${ISSUER}/protocol/openid-connect/certs`,
          end_session_endpoint: `${ISSUER}/protocol/openid-connect/logout`,
          userinfo_endpoint: `${ISSUER}/protocol/openid-connect/userinfo`,
        });
      case '/protocol/openid-connect/certs':
        return json(route, { keys: [jwk] });
      case '/protocol/openid-connect/auth': {
        nonce = url.searchParams.get('nonce') ?? '';
        const back = new URL(url.searchParams.get('redirect_uri')!);
        back.searchParams.set('code', 'e2e-code');
        back.searchParams.set('state', url.searchParams.get('state') ?? '');
        return route.fulfill({ status: 302, headers: { location: back.toString() } });
      }
      case '/protocol/openid-connect/token': {
        const issuedAt = Math.floor((now?.getTime() ?? Date.now()) / 1000);
        const common = { iss: ISSUER, sub: user.sub, iat: issuedAt, exp: issuedAt + 3600 };
        const accessToken = jwt({ ...common, aud: ['api-gateway'], scope: scopes });
        const digest = createHash('sha256').update(accessToken).digest();
        const idToken = jwt({
          ...common,
          aud: CLIENT_ID,
          nonce,
          name: user.name,
          preferred_username: user.sub,
          at_hash: b64url(digest.subarray(0, digest.length / 2)),
        });
        return json(route, {
          access_token: accessToken,
          id_token: idToken,
          token_type: 'Bearer',
          expires_in: 3600,
          scope: scopes,
        });
      }
      default:
        return route.fulfill({ status: 404, headers: cors });
    }
  });
}

type Handler = (request: Request) => { status?: number; body: unknown } | unknown;

/** A scripted API: unmatched calls answer 404 with a problem body, and every call is recorded. */
export class FakeApi {
  readonly requests: Request[] = [];
  private readonly handlers: { method: string; path: RegExp; handler: Handler }[] = [];

  on(method: string, path: string | RegExp, handler: Handler): this {
    const pattern = typeof path === 'string' ? new RegExp(`^${path}$`) : path;
    this.handlers.unshift({ method, path: pattern, handler });
    return this;
  }

  calls(method: string, path: string): Request[] {
    return this.requests.filter((r) => r.method() === method && new URL(r.url()).pathname === path);
  }

  async install(page: Page): Promise<void> {
    await page.route(`${API}/**`, (route) => {
      const request = route.request();
      if (request.method() === 'OPTIONS') {
        return route.fulfill({ status: 204, headers: cors });
      }
      this.requests.push(request);
      const path = new URL(request.url()).pathname;
      const match = this.handlers.find((h) => h.method === request.method() && h.path.test(path));
      if (!match) {
        return json(route, { title: 'Not Found', status: 404, detail: `No fake for ${path}` }, 404);
      }
      const result = match.handler(request);
      if (result && typeof result === 'object' && 'body' in result) {
        const { status, body } = result as { status?: number; body: unknown };
        return json(route, body, status ?? 200);
      }
      return json(route, result);
    });
  }
}

const STEWARD_SCOPES = 'openid profile email recall:read recall:write recall:approve trace:read';

export const test = base.extend<{ api: FakeApi; scopes: string; now: Date | null }>({
  scopes: [STEWARD_SCOPES, { option: true }],
  /** Stops the page's clock, for tests that compare what it shows. */
  now: [null, { option: true }],
  api: async ({ page, scopes, now }, use) => {
    if (now) {
      await page.clock.setFixedTime(now);
    }
    const api = new FakeApi();
    await api.install(page);
    await fakeIdentityProvider(page, { sub: 'steward-1', name: 'Sam Steward' }, scopes, now);
    await use(api);
  },
});

export { expect } from '@playwright/test';
