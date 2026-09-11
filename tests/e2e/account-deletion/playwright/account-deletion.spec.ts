/**
 * Playwright companion for account deletion (tickets 2217–2218).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-ACCOUNT-DELETION";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes request, revoke, clear, completed", async ({ page }) => {
    await page.goto("/e2e/bridge/account-deletion");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    for (const step of [
      "request_deletion",
      "revoke_sessions",
      "clear_queues_stores",
      "status_completion",
    ]) {
      await expect(page.getByTestId(`step-${step}`)).toBeVisible({ timeout: 120_000 });
    }
    await expect(page.getByTestId("sessions-revoked")).toHaveText("true");
    await expect(page.getByTestId("status")).toHaveText("completed");
  });
});
