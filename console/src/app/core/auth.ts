import { Injectable, inject, signal } from '@angular/core';
import { CanActivateFn } from '@angular/router';
import { OAuthService } from 'angular-oauth2-oidc';
import { APP_CONFIG } from './config';

/** Authorization code flow with PKCE against Keycloak. */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly oauth = inject(OAuthService);
  private readonly config = inject(APP_CONFIG);

  readonly userId = signal<string | null>(null);
  readonly userName = signal<string | null>(null);
  readonly displayName = signal<string | null>(null);

  async init(): Promise<void> {
    this.oauth.configure({
      issuer: this.config.issuer,
      clientId: this.config.clientId,
      redirectUri: window.location.origin + '/',
      postLogoutRedirectUri: window.location.origin + '/',
      responseType: 'code',
      scope: this.config.scope,
      requireHttps: this.config.issuer.startsWith('https:'),
      preserveRequestedRoute: true,
    });
    this.oauth.setupAutomaticSilentRefresh();
    await this.oauth.loadDiscoveryDocumentAndLogin();
    const claims = this.oauth.getIdentityClaims() as Record<string, string> | null;
    this.userId.set(claims?.['sub'] ?? null);
    this.userName.set(claims?.['preferred_username'] ?? claims?.['name'] ?? null);
    this.displayName.set(claims?.['name'] ?? claims?.['preferred_username'] ?? null);
  }

  isLoggedIn(): boolean {
    return this.oauth.hasValidAccessToken();
  }

  logout(): void {
    this.oauth.logOut();
  }
}

export const authGuard: CanActivateFn = () => inject(AuthService).isLoggedIn();
