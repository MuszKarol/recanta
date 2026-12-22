FROM node:22-alpine@sha256:83d923b3c7447fd998cbada9d918d67f64efc7375a104f4ce681f0e8cd496400 AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.29-alpine@sha256:0c79d56aee561a1d81c63f00eee5fb5fe29279560cdc55e91425133104c7fbe6
COPY docker/nginx.conf /etc/nginx/conf.d/default.conf
COPY docker/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY docker/config.json.template /etc/recanta/config.json.template
COPY --chmod=755 docker/40-console-config.sh /docker-entrypoint.d/40-console-config.sh
COPY --from=build /app/dist/console/browser /usr/share/nginx/html
ENV API_URL=http://localhost:8080 \
    OIDC_ISSUER=http://localhost:8081/realms/recanta \
    OIDC_CLIENT_ID=console \
    OIDC_SCOPE="openid profile email"
EXPOSE 8080
