/**
 * Playwright admin/user bridge for moderation appeal (ticket 2219).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-MODERATION-APPEAL";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes report, action, notice, appeal, independent decision", async ({ page }) => {
    await page.goto("/e2e/bridge/moderation-appeal");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    for (const step of [
      "report",
      "moderator_action",
      "user_notice",
      "appeal",
      "independent_decision",
    ]) {
      await expect(page.getByTestId(`step-${step}`)).toBeVisible({ timeout: 180_000 });
    }
    await expect(page.getByTestId("independent-decision")).toHaveText("true");
    await expect(page.getByTestId("reporter-identity-leaked")).toHaveText("false");
  });
});
