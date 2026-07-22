import {expect, test} from "@playwright/test";

test("serves the accessible administration shell", async ({page}) => {
  await page.goto("/");
  await expect(page.getByRole("heading", {name: "Minduel Administration"})).toBeVisible();
  await expect(page.locator('script[src$=".map"]')).toHaveCount(0);
});
