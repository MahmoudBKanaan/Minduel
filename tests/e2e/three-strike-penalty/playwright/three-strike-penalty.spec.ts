/**
 * Playwright companion for three-strike penalty (tickets 2201–2202).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-THREE-STRIKE-PENALTY";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes hidden strikes and single −10 penalty", async ({ page }) => {
    await page.goto("/e2e/bridge/three-strike-penalty");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("unfair-count")).toHaveText("3");
    await expect(page.getByTestId("strikes-hidden-during-battle")).toHaveText("true");
    await expect(page.getByTestId("strike-penalty")).toHaveText("10");
    await expect(page.getByTestId("automatic-loss")).toHaveText("false");
    const body = await page.locator("body").innerText();
    expect(body.toLowerCase()).not.toContain("bearer ");
  });
});
