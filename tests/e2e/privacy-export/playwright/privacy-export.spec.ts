/**
 * Playwright companion for privacy export (tickets 2215–2216).
 */
import { expect, test } from "@playwright/test";

const scenario = "E2E-PRIVACY-EXPORT";

test.describe(scenario, () => {
  test.skip(!process.env.PLAYWRIGHT_BASE_URL, "Requires PLAYWRIGHT_BASE_URL for staging bridge");

  test("bridge exposes request, build, download, expire", async ({ page }) => {
    await page.goto("/e2e/bridge/privacy-export");
    await expect(page.getByTestId("scenario-id")).toHaveText(scenario);
    for (const step of ["request_export", "build_export", "download_export", "expire_export"]) {
      await expect(page.getByTestId(`step-${step}`)).toBeVisible({ timeout: 120_000 });
    }
    await expect(page.getByTestId("call-recordings")).toHaveText("none");
    const body = await page.locator("body").innerText();
    expect(body.toLowerCase()).not.toContain("bearer ");
  });
});
