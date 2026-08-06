/**
 * Playwright companion for maintenance + protocol routing (tickets 2221–2222).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-MAINTENANCE-UPDATE";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes partial maintenance and update-required routing", async ({ page }) => {
    await page.goto("/e2e/bridge/maintenance-update");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    for (const step of [
      "splash_session_restore",
      "partial_maintenance",
      "clear_maintenance",
      "below_minimum_protocol",
      "minimum_protocol_ok",
    ]) {
      await expect(page.getByTestId(`step-${step}`)).toBeVisible({ timeout: 120_000 });
    }
    await expect(page.getByTestId("required-update")).toHaveText("true");
  });
});
