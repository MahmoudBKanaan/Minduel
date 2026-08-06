/**
 * Playwright companion for ten-round all-fair battle (ticket 2199).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-TEN-ROUND-ALL-FAIR";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes ten rounds fair path and ordinary winner", async ({ page }) => {
    await page.goto("/e2e/bridge/ten-round-all-fair");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("rounds")).toHaveText("10");
    await expect(page.getByTestId("fairness")).toHaveText("all_fair");
    await expect(page.getByTestId("strikes")).toHaveText("0");
    await expect(page.getByTestId("result")).toHaveText("ordinary_winner");
    await expect(page.getByTestId("score-lock-before-reveal")).toHaveText("true");
    const body = await page.locator("body").innerText();
    expect(body.toLowerCase()).not.toContain("bearer ");
  });
});
