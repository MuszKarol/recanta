FROM node:22-alpine AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginxinc/nginx-unprivileged:1.29-alpine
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
