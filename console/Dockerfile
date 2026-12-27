FROM node:26-alpine@sha256:5f34ae846dc28d3666d2929d94301a3cf79ca946c36f467525ee869dfb171e33 AS build
WORKDIR /app
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:1.31-alpine-slim@sha256:16e1ee2677b0d3bd86f318c5d92e53e77fd84ee60a51313f712b805367059865 AS runtime
# Installs the security fixes released since the base image was built.
RUN apk upgrade --no-cache
COPY docker/nginx.conf /etc/nginx/nginx.conf
COPY docker/security-headers.conf /etc/nginx/snippets/security-headers.conf
COPY docker/config.json.template /etc/recanta/config.json.template
COPY --chmod=755 docker/40-console-config.sh /docker-entrypoint.d/40-console-config.sh
COPY --from=build /app/dist/console/browser /usr/share/nginx/html
ENV API_URL=http://localhost:8080 \
    OIDC_ISSUER=http://localhost:8081/realms/recanta \
    OIDC_CLIENT_ID=console \
    OIDC_SCOPE="openid profile email"
USER 101
EXPOSE 8080
