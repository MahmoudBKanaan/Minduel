# syntax=docker/dockerfile:1.12
ARG NODE_BUILD_IMAGE
ARG WEB_RUNTIME_IMAGE

FROM ${NODE_BUILD_IMAGE} AS build
WORKDIR /workspace/admin-web
RUN test "$(node --version)" = "v24.18.0" && corepack enable && corepack prepare pnpm@11.4.0 --activate
COPY admin-web/package.json admin-web/pnpm-lock.yaml admin-web/pnpm-workspace.yaml ./
RUN --mount=type=cache,id=minduel-pnpm,target=/pnpm/store pnpm config set store-dir /pnpm/store && pnpm install --frozen-lockfile
COPY admin-web/ ./
ARG VITE_API_BASE_URL
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}
RUN pnpm typecheck && pnpm lint && pnpm test:a11y && pnpm exec vite build && node scripts/verify-production-output.mjs

FROM ${WEB_RUNTIME_IMAGE} AS runtime
COPY admin-web/container/nginx.conf /etc/nginx/nginx.conf
COPY --from=build --chown=101:101 /workspace/admin-web/dist/ /usr/share/nginx/html/
USER 101:101
EXPOSE 8080
ENTRYPOINT ["nginx", "-g", "daemon off;"]
