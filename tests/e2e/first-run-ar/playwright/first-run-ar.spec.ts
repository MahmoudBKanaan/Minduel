/**
 * Playwright companion for first-run AR RTL (ticket 2193).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-FIRST-RUN-AR";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge reports Arabic RTL first-run markers", async ({ page }) => {
    await page.goto("/e2e/bridge/first-run-ar");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("language")).toHaveText("ar");
    await expect(page.getByTestId("dir")).toHaveAttribute("dir", "rtl");
    for (const step of [
      "language_ar",
      "onboarding",
      "policies",
      "auth",
      "alias_avatar",
      "assessment_100",
      "vector_summary",
      "home",
    ]) {
      await expect(page.getByTestId(`step-${step}`)).toBeVisible({ timeout: 120_000 });
    }
    const body = await page.locator("body").innerText();
    expect(body.toLowerCase()).not.toContain("bearer ");
  });
});
