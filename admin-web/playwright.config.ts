import {defineConfig, devices} from "@playwright/test";

const webServer = process.env.PLAYWRIGHT_BASE_URL
  ? {}
  : {
      webServer: {
        command: "pnpm vite preview --host 127.0.0.1 --port 9001",
        port: 9001,
        reuseExistingServer: !process.env.CI,
      },
    };

export default defineConfig({
  testDir: "./src/test/e2e",
  outputDir: process.env.PLAYWRIGHT_OUTPUT_DIR ?? "test-results",
  fullyParallel: true,
  forbidOnly: Boolean(process.env.CI),
  retries: process.env.CI ? 2 : 0,
  reporter: [["list"], ["html", {open: "never"}]],
  use: {
    baseURL: process.env.PLAYWRIGHT_BASE_URL ?? "http://127.0.0.1:9001",
    ignoreHTTPSErrors: process.env.PLAYWRIGHT_LIVE_ADMIN === "1",
    screenshot: "only-on-failure",
    video: "retain-on-failure",
    trace: "retain-on-failure",
  },
  projects: [{name: "chromium", use: {...devices["Desktop Chrome"]}}],
  ...webServer,
});
