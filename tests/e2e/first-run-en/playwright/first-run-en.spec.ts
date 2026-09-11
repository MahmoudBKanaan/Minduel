/**
 * Playwright companion for first-run EN (ticket 2191).
 * Primary product surface is Android; this spec exercises optional admin/web
 * observability bridge or device-farm bridge pages when PLAYWRIGHT_BASE_URL is set.
 * Does not capture tokens or production PII.
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-FIRST-RUN-EN";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge reports first-run EN step markers without sensitive payloads", async ({ page }) => {
    await page.goto("/e2e/bridge/first-run-en");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    await expect(page.getByTestId("language")).toHaveText("en");
    for (const step of [
      "language_en",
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
    expect(body.toLowerCase()).not.toMatch(/eyj[a-z0-9_-]+\.[a-z0-9_-]+\./i);
  });
});
