import react from "@vitejs/plugin-react";
import {loadEnv} from "vite";
import {defineConfig} from "vitest/config";

const ALLOWED_CLIENT_ENVIRONMENT = new Set(["VITE_API_BASE_URL"]);

export default defineConfig(({mode}) => {
  const apiProxy = process.env.MINDUEL_ADMIN_API_PROXY ?? "https://admin.minduel.local";
  const publicApiProxy =
    process.env.MINDUEL_PUBLIC_API_PROXY ??
    (process.env.MINDUEL_ADMIN_API_PROXY === undefined ? "https://api.minduel.local" : apiProxy);
  const behindLocalProxy = process.env.MINDUEL_ADMIN_DEV_PROXY === "true";
  const clientEnvironment = loadEnv(mode, process.cwd(), "VITE_");
  const unexpected = Object.keys(clientEnvironment).filter(
    (name) => !ALLOWED_CLIENT_ENVIRONMENT.has(name),
  );
  if (unexpected.length > 0) {
    throw new Error(`Unapproved client environment variables: ${unexpected.join(", ")}`);
  }

  return {
    plugins: [
      react(),
      {
        name: "admin-development-csp",
        apply: "serve",
        // React Refresh and Vite inject scripts/styles during development only.
        transformIndexHtml: (html) =>
          html
            .replace("script-src 'self';", "script-src 'self' 'unsafe-inline';")
            .replace("style-src 'self';", "style-src 'self' 'unsafe-inline';"),
      },
    ],
    server: {
      host: "127.0.0.1",
      port: 9001,
      strictPort: true,
      allowedHosts: ["admin.minduel.local"],
      fs: {strict: true, allow: [process.cwd()]},
      watch: {
        usePolling: process.env.MINDUEL_ADMIN_WATCH_POLLING === "true",
        interval: 1000,
        ignored: ["**/node_modules/**", "**/dist/**", "**/build/**", "**/.git/**"],
      },
      ...(behindLocalProxy ? {hmr: {protocol: "wss" as const, clientPort: 443}} : {}),
      proxy: {
        "/v1/status": {target: publicApiProxy, changeOrigin: true, secure: false},
        "/admin/v1/": {target: apiProxy, changeOrigin: true, secure: false},
        "/admin-api/": {
          target: apiProxy,
          changeOrigin: true,
          secure: false,
          rewrite: (path) => path.replace(/^\/admin-api\//, "/admin/v1/"),
        },
      },
    },
    build: {
      sourcemap: mode === "production" ? false : "hidden",
      assetsInlineLimit: 0,
      cssCodeSplit: true,
      modulePreload: {polyfill: false},
    },
    define: {
      "import.meta.env.VITE_API_BASE_URL": JSON.stringify(
        clientEnvironment.VITE_API_BASE_URL ?? "",
      ),
    },
    test: {
      environment: "jsdom",
      globals: true,
      setupFiles: ["./src/test/setup.ts"],
      include: ["src/**/*.test.{ts,tsx}"],
      coverage: {reporter: ["text", "json", "html"]},
    },
  };
});
