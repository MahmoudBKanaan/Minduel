# syntax=docker/dockerfile:1.12
ARG NODE_BUILD_IMAGE=docker.io/library/node:24.18.0-bookworm-slim@sha256:6f7b03f7c2c8e2e784dcf9295400527b9b1270fd37b7e9a7285cf83b6951452d
ARG WEB_RUNTIME_IMAGE=docker.io/nginxinc/nginx-unprivileged:1.31.3-alpine3.24@sha256:a6c3ec0c0d249d68b0682df854d4a9e222b90fb607dc3fcf2f1d2fcbc85d347e

FROM ${NODE_BUILD_IMAGE} AS dependencies
WORKDIR /workspace/admin-web
RUN test "$(node --version)" = "v24.18.0" && corepack enable && corepack prepare pnpm@11.4.0 --activate
COPY admin-web/package.json admin-web/pnpm-lock.yaml admin-web/pnpm-workspace.yaml ./
RUN --mount=type=cache,id=minduel-pnpm,target=/pnpm/store pnpm config set store-dir /pnpm/store && pnpm install --frozen-lockfile

FROM dependencies AS development
RUN mkdir -p node_modules/.vite node_modules/.vite-temp && chown node:node node_modules/.vite node_modules/.vite-temp
USER node
EXPOSE 8080
CMD ["node", "node_modules/vite/bin/vite.js", "--host", "0.0.0.0", "--port", "8080"]

FROM dependencies AS build
COPY admin-web/ ./
COPY docs/release/release-gates.yaml /workspace/docs/release/release-gates.yaml
ARG VITE_API_BASE_URL
ENV VITE_API_BASE_URL=${VITE_API_BASE_URL}
RUN pnpm typecheck && pnpm lint && pnpm test:a11y && pnpm release-gates:check && pnpm exec vite build && node scripts/verify-production-output.mjs

FROM ${WEB_RUNTIME_IMAGE} AS runtime
COPY admin-web/container/nginx.conf /etc/nginx/nginx.conf
COPY --from=build --chown=101:101 /workspace/admin-web/dist/ /usr/share/nginx/html/
USER 101:101
EXPOSE 8080
ENTRYPOINT ["nginx", "-g", "daemon off;"]
