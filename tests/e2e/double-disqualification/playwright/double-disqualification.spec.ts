/**
 * Playwright companion for double disqualification (tickets 2205–2206).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-DOUBLE-DISQUALIFICATION";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes both auto-loss, no winner, zero XP", async ({ page }) => {
    await page.goto("/e2e/bridge/double-disqualification");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("both-auto-loss")).toHaveText("true");
    await expect(page.getByTestId("result")).toHaveText("double_disqualification");
    await expect(page.getByTestId("winner")).toHaveText("none");
    await expect(page.getByTestId("experience")).toHaveText("0");
  });
});
