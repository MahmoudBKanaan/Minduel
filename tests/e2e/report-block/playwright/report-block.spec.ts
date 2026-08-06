/**
 * Playwright companion for report + block (tickets 2213–2214).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-REPORT-BLOCK";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes leave, report, block, no future match", async ({ page }) => {
    await page.goto("/e2e/bridge/report-block");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("left-for-safety")).toHaveText("true");
    await expect(page.getByTestId("report-created")).toHaveText("true");
    await expect(page.getByTestId("block-immediate")).toHaveText("true");
    await expect(page.getByTestId("future-match-prevented")).toHaveText("true");
    await expect(page.getByTestId("audio-evidence")).toHaveText("none");
  });
});
