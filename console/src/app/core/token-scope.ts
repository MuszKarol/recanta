import { OAuthResourceServerConfig } from 'angular-oauth2-oidc';

/**
 * Matches request URLs under the API base by parsed origin and path, not by string prefix, so
 * `https://api.example.evil.test` or another origin never matches `https://api.example`.
 */
export function underApi(apiUrl: string, base = globalThis.location?.origin ?? 'http://localhost') {
  const api = new URL(apiUrl.replace(/\/*$/, '/'), base);
  const path = api.pathname.toLowerCase();
  return (url: string): boolean => {
    let target: URL;
    try {
      target = new URL(url, base);
    } catch {
      return false;
    }
    return (
      target.origin === api.origin &&
      target.username === '' &&
      target.password === '' &&
      target.pathname.toLowerCase().startsWith(path)
    );
  };
}

export function resourceServer(apiUrl: string): OAuthResourceServerConfig {
  return { customUrlValidation: underApi(apiUrl), sendAccessToken: true };
}
