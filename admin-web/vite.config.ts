import react from "@vitejs/plugin-react";
import {loadEnv} from "vite";
import {defineConfig} from "vitest/config";

const ALLOWED_CLIENT_ENVIRONMENT = new Set(["VITE_API_BASE_URL"]);

export default defineConfig(({mode}) => {
  const clientEnvironment = loadEnv(mode, process.cwd(), "VITE_");
  const unexpected = Object.keys(clientEnvironment).filter(
    (name) => !ALLOWED_CLIENT_ENVIRONMENT.has(name),
  );
  if (unexpected.length > 0) {
    throw new Error(`Unapproved client environment variables: ${unexpected.join(", ")}`);
  }

  return {
    plugins: [react()],
    server: {
      host: "127.0.0.1",
      port: 9001,
      strictPort: true,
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
