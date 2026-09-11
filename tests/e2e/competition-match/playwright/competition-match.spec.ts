/**
 * Playwright companion for competition-match (tickets 2197–2198).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-COMPETITION-MATCH";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes exact-queue accept and direct battle start", async ({ page }) => {
    await page.goto("/e2e/bridge/competition-match");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("clients")).toHaveText("2");
    for (const step of [
      "select_competition",
      "join_exact_queue",
      "reserve",
      "accept",
      "media_join",
      "direct_battle_start",
    ]) {
      await expect(page.getByTestId(`step-${step}`)).toBeVisible({ timeout: 180_000 });
    }
    await expect(page.getByTestId("four-options")).toHaveText("skipped");
    await expect(page.getByTestId("recording")).toHaveText("disabled");
  });
});
