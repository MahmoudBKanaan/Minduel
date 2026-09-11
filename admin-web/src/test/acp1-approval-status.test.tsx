/**
 * Ticket 2373: Assessment pack page displays CANDIDATE, PILOT, CALIBRATED,
 * PRODUCTION_APPROVED prominently.
 */
import {readFileSync} from "node:fs";
import {resolve} from "node:path";
import {describe, expect, it} from "vitest";
import {ACP1_APPROVAL_STATES, acp1StatusTone} from "../features/studio/data";

describe("ACP-1 approval status display", () => {
  it("exposes all four lifecycle labels in data contract", () => {
    expect([...ACP1_APPROVAL_STATES]).toEqual([
      "CANDIDATE",
      "PILOT",
      "CALIBRATED",
      "PRODUCTION_APPROVED",
    ]);
    expect(acp1StatusTone("CANDIDATE")).toBe("critical");
    expect(acp1StatusTone("PILOT")).toBe("warning");
    expect(acp1StatusTone("CALIBRATED")).toBe("info");
    expect(acp1StatusTone("PRODUCTION_APPROVED")).toBe("positive");
  });

  it("does not render the deterministic ACP-1 candidate in the runtime assessment screen", () => {
    const source = readFileSync(resolve("src/features/studio/pages/ContentPages.tsx"), "utf8");
    expect(source).not.toContain("acp1PackMeta");
    expect(source).toContain("repository.assessmentPacks");
  });
});
