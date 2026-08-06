/**
 * Playwright companion for disconnect grace expiry (tickets 2211–2212).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-DISCONNECT-EXPIRY";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes grace expiry, termination, zero forfeit XP", async ({ page }) => {
    await page.goto("/e2e/bridge/disconnect-expiry");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("within-grace")).toHaveText("false");
    await expect(page.getByTestId("grace-expired")).toHaveText("true");
    await expect(page.getByTestId("configured-termination")).toHaveText("true");
    await expect(page.getByTestId("experience")).toHaveText("0");
  });
});
