# 0015. Console on Angular with Bootstrap

- Status: accepted
- Date: 2026-12-10

## Context

The revised architecture (version 1.1) replaces the React stack with Angular, Bootstrap and SCSS for the console, with a simple corporate look and a small color palette. The console serves stewards and the DPO: recalls, the review queue, knowledge spaces, agent grants and the audit trace.

## Decision

- Angular standalone components with signals, lazy-loaded routes and strict templates. No state library: pages load through thin typed API clients, one per backend area.
- Bootstrap 5 compiled from SCSS with a single theme file (`src/theme.scss`) that sets the palette; components reuse those variables instead of their own colors.
- Sign-in uses `angular-oauth2-oidc` with the authorization code flow and PKCE against Keycloak. The access token is attached only to calls to the gateway URL.
- Runtime configuration (`config.json`: gateway URL, issuer, client id, scopes) is loaded before bootstrap. The nginx image renders it from environment variables, so one image runs in every environment.
- The console calls services only through `api-gateway`. The gateway allows configured browser origins (`CONSOLE_ORIGINS`), and the shared security chain applies that CORS policy before authentication.
- Recall rules that drive the screens (who may approve, what can be cancelled or closed, the GDPR deadline) live in plain functions with unit tests; the server still decides.
- Unit tests run on Vitest through the Angular test builder; formatting is checked with Prettier.

## Consequences

- The console has its own Node toolchain next to Gradle; CI builds both.
- UI text is English for now; Angular i18n can add Polish later without changing components.
