import {readFileSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";
import {describe, expect, it} from "vitest";

const sourceRoot = join(dirname(fileURLToPath(import.meta.url)), "..");

describe("borderless Material 3 visual policy", () => {
  it("loads the borderless policy after every other SPA stylesheet", () => {
    const main = readFileSync(join(sourceRoot, "main.tsx"), "utf8");
    const pagesIndex = main.indexOf('import "./styles/pages.css"');
    const policyIndex = main.indexOf('import "./styles/borderless-m3.css"');

    expect(pagesIndex).toBeGreaterThan(-1);
    expect(policyIndex).toBeGreaterThan(pagesIndex);
  });

  it("removes borders globally and preserves shadow-based keyboard focus", () => {
    const policy = readFileSync(join(sourceRoot, "styles", "borderless-m3.css"), "utf8");

    expect(policy).toContain("*::before");
    expect(policy).toContain("border-width: 0 !important");
    expect(policy).toContain("border-style: none !important");
    expect(policy).toContain("outline: 0 !important");
    expect(policy).toContain("box-shadow: var(--focus-ring-shadow), var(--elevation-2) !important");
  });

  it("provides elevation replacements for shared UI primitives", () => {
    const policy = readFileSync(join(sourceRoot, "styles", "borderless-m3.css"), "utf8");

    for (const selector of [
      ".button--outlined",
      ".card",
      ".text-input",
      ".chip--selected",
      ".switch-track",
      ".banner",
      ".table-scroll",
      ".detail-list__row",
      ".stat-card",
    ]) {
      expect(policy).toContain(selector);
    }
  });

  it("renders every table row as a separate elevated surface without zebra stripes", () => {
    const borderless = readFileSync(join(sourceRoot, "styles", "borderless-m3.css"), "utf8");
    const management = readFileSync(join(sourceRoot, "styles", "management.css"), "utf8");

    expect(borderless).not.toContain(".data-table tbody tr:nth-child(even)");
    expect(management).not.toContain(".data-table tbody tr:nth-child(even)");
    expect(management).toContain("border-spacing: 0 var(--space-3)");
    expect(management).toContain(".data-table tbody tr {");
    expect(management).toContain("box-shadow: var(--elevation-3)");
    expect(management).toContain("border-start-start-radius: var(--radius-lg)");
    expect(management).toContain("border-start-end-radius: var(--radius-lg)");
  });
});
