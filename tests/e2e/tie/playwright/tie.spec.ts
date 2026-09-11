/**
 * Playwright companion for tie / zero experience (tickets 2207–2208).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-TIE";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes equal adjusted scores, tie, zero XP", async ({ page }) => {
    await page.goto("/e2e/bridge/tie");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("equal-adjusted-scores")).toHaveText("true");
    await expect(page.getByTestId("automatic-loss")).toHaveText("false");
    await expect(page.getByTestId("result")).toHaveText("tie");
    await expect(page.getByTestId("experience")).toHaveText("0");
  });
});
