import assert from "node:assert/strict";
import {writeFile, unlink} from "node:fs/promises";
import {URL} from "node:url";
import {chromium} from "@playwright/test";

// Opt-in integration check: creates its own temporary modules, then removes them.
const name = `HmrProbe${Date.now()}`;
const source = new URL(`../src/${name}.tsx`, import.meta.url);
const style = new URL(`../src/${name}.css`, import.meta.url);
const entry = new URL(`../src/${name}Entry.tsx`, import.meta.url);
const component = `import {useState} from "react";
export default function Probe() {
  const [value, setValue] = useState("");
  return <section className="hmr-probe"><span>HMR before</span><input aria-label="HMR state" value={value} onChange={event => setValue(event.target.value)}/></section>;
}`;
let browser;
try {
  await writeFile(source, component);
  await writeFile(style, ".hmr-probe { background-color: rgb(17, 34, 51); }");
  await writeFile(
    entry,
    `import {createRoot} from "react-dom/client";
import Probe from "./${name}";
import "./${name}.css";
createRoot(document.getElementById("hmr-probe-root")!).render(<Probe/>);`,
  );
  browser = await chromium.launch();
  const page = await browser.newPage({ignoreHTTPSErrors: true});
  await page.goto(process.env.ADMIN_DEV_URL ?? "https://admin.minduel.local/login");
  await page.getByRole("heading", {level: 1}).waitFor();
  const api = await page.request.get(new URL("/admin/v1/auth/me", page.url()).href);
  assert.equal(api.status(), 401, "Administrator API must still reach the backend");
  assert.match(api.headers()["content-type"], /json/);
  await page.evaluate(async (moduleName) => {
    const root = document.createElement("div");
    root.id = "hmr-probe-root";
    document.body.append(root);
    await import(`/src/${moduleName}Entry.tsx`);
  }, name);
  await page.getByText("HMR before", {exact: true}).waitFor();
  await page.getByRole("textbox", {name: "HMR state"}).fill("preserved through refresh");
  await writeFile(source, component.replace("HMR before", "HMR after"));
  await page.getByText("HMR after", {exact: true}).waitFor({timeout: 30_000});
  assert.equal(
    await page.getByRole("textbox", {name: "HMR state"}).inputValue(),
    "preserved through refresh",
  );
  await writeFile(style, ".hmr-probe { background-color: rgb(51, 34, 17); }");
  await page.waitForFunction(
    () =>
      window.getComputedStyle(document.querySelector(".hmr-probe")).backgroundColor ===
      "rgb(51, 34, 17)",
  );
  console.log(
    "PASS: React source and CSS hot reload over HTTPS; form state preserved; administrator API connected.",
  );
} finally {
  await browser?.close();
  await Promise.all(
    [entry, source, style].map((file) =>
      unlink(file).catch((error) => {
        if (error.code !== "ENOENT") throw error;
      }),
    ),
  );
}
