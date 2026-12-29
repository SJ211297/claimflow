# 먼저 web/에서 npm run build 로 화면을 만든 뒤 저장소 루트에서 빌드한다.
FROM caddy:2-alpine
COPY deploy/Caddyfile /etc/caddy/Caddyfile
COPY web/dist /srv
