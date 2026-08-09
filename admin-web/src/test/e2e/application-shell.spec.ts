import {expect, test} from "@playwright/test";

test("serves the accessible administration shell", async ({page}) => {
  await page.goto("/");
  await expect(page).toHaveURL(/\/login$/);
  await expect(page.getByRole("heading", {level: 1})).toBeVisible();
  await expect(page.locator('script[src$=".map"]')).toHaveCount(0);
});
