/**
 * Playwright companion for disconnect/reconnect within grace (ticket 2209).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-DISCONNECT-RECONNECT";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes grace disconnect, snapshot, continuation", async ({ page }) => {
    await page.goto("/e2e/bridge/disconnect-reconnect");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("within-grace")).toHaveText("true");
    await expect(page.getByTestId("snapshot")).toHaveText("true");
    await expect(page.getByTestId("replay")).toHaveText("true");
    await expect(page.getByTestId("battle-continues")).toHaveText("true");
    await expect(page.getByTestId("server-authority")).toHaveText("true");
  });
});
