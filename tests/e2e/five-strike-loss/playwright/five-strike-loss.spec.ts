/**
 * Playwright companion for five-strike automatic loss (ticket 2203).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-FIVE-STRIKE-LOSS";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes five strikes, full battle, other wins regardless of score", async ({
    page,
  }) => {
    await page.goto("/e2e/bridge/five-strike-loss");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("unfair-count")).toHaveText("5");
    await expect(page.getByTestId("automatic-loss")).toHaveText("true");
    await expect(page.getByTestId("battle-continued-ten-rounds")).toHaveText("true");
    await expect(page.getByTestId("other-wins-regardless-of-score")).toHaveText("true");
    await expect(page.getByTestId("double-dq")).toHaveText("false");
  });
});
