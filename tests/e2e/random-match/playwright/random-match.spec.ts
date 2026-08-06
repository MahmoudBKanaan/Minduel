/**
 * Playwright companion for random-match dual-client (ticket 2195).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-RANDOM-MATCH";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes dual-client queue/reserve/accept/media/vote markers", async ({ page }) => {
    await page.goto("/e2e/bridge/random-match");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("clients")).toHaveText("2");
    for (const step of [
      "join_random_queue",
      "reserve",
      "accept",
      "media_join",
      "four_recommendations",
      "common_vote",
      "battle_start",
    ]) {
      await expect(page.getByTestId(`step-${step}`)).toBeVisible({ timeout: 180_000 });
    }
    await expect(page.getByTestId("recommendation-count")).toHaveText("4");
    await expect(page.getByTestId("recording")).toHaveText("disabled");
  });
});
