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
  private readonly scopes = signal<string[] | null>(null);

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
    this.oauth.events.subscribe((event) => {
      if (event.type === 'token_received') {
        this.readScopes();
      }
    });
    await this.oauth.loadDiscoveryDocumentAndLogin();
    this.readScopes();
    const claims = this.oauth.getIdentityClaims() as Record<string, string> | null;
    this.userId.set(claims?.['sub'] ?? null);
    this.userName.set(claims?.['preferred_username'] ?? claims?.['name'] ?? null);
    this.displayName.set(claims?.['name'] ?? claims?.['preferred_username'] ?? null);
  }

  isLoggedIn(): boolean {
    return this.oauth.hasValidAccessToken();
  }

  /** For hiding what the API would refuse. Unknown scopes count as granted: the API decides anyway. */
  hasScope(scope: string): boolean {
    return this.scopes()?.includes(scope) ?? true;
  }

  private readScopes(): void {
    this.scopes.set(this.oauth.getGrantedScopes() as string[] | null);
  }

  logout(): void {
    this.oauth.logOut();
  }
}

export const authGuard: CanActivateFn = () => inject(AuthService).isLoggedIn();
