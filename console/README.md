# Recanta console

Angular, Bootstrap and SCSS web console for stewards and the DPO: recalls, review queue, knowledge spaces, agent grants and the audit trace. It signs in through Keycloak (authorization code with PKCE) and calls services through `api-gateway`.

## Run

```bash
npm ci
npm start            # http://localhost:4200
npm test             # unit tests (Vitest)
npm run format:check
npm run build        # output in dist/console/browser
```

## Configuration

`public/config.json` is read at startup:

| Key | Meaning |
| --- | --- |
| `apiUrl` | Gateway base URL |
| `issuer` | Keycloak realm URL |
| `clientId` | Public OIDC client of the console |
| `scope` | Requested scopes |

The container image renders the same file from `API_URL`, `OIDC_ISSUER`, `OIDC_CLIENT_ID` and `OIDC_SCOPE`, so one image serves every environment.
