/**
 * Admin-web a11y policy unit tests (tickets 2336–2341).
 * Does not run browser e2e.
 */
import {readFileSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";
import {describe, expect, it} from "vitest";
import {
  MIN_ADMIN_TARGET_CSS_PX,
  MIN_ANDROID_TOUCH_DP,
  meetsAdminWebMinimum,
  meetsAndroidMinimum,
} from "../a11y/accessibleTargets";
import {
  ADMIN_SHELL_ORDER,
  isLogicalOrder,
  orderedFocusIds,
  readingDirection,
} from "../a11y/focusOrder";
import {REQUIRED_PAIRS, meetsAa, verifyAllPairs} from "../a11y/contrast";
import {allProvideNonColorCue, presentation} from "../a11y/statusSemantics";
import {durationMs, retainsStateFeedback, shouldAnimate} from "../a11y/reducedMotion";

const stylesRoot = join(dirname(fileURLToPath(import.meta.url)), "..", "styles");

describe("2336 touch targets", () => {
  it("defines 48dp android and 44px admin minima", () => {
    expect(MIN_ANDROID_TOUCH_DP).toBe(48);
    expect(MIN_ADMIN_TARGET_CSS_PX).toBe(44);
    expect(meetsAndroidMinimum(48, 48)).toBe(true);
    expect(meetsAdminWebMinimum(44, 44)).toBe(true);
    expect(meetsAdminWebMinimum(40, 44)).toBe(false);
  });

  it("tokens.css and global.css enforce min targets", () => {
    const tokens = readFileSync(join(stylesRoot, "tokens.css"), "utf8");
    const global = readFileSync(join(stylesRoot, "global.css"), "utf8");
    expect(tokens).toContain("--md-min-target");
    expect(global).toContain("min-height: var(--md-min-target)");
  });
});

describe("2337 focus order", () => {
  it("keeps logical order for rtl and ltr", () => {
    expect(readingDirection("ar")).toBe("rtl");
    expect(readingDirection("en")).toBe("ltr");
    const order = orderedFocusIds(["save"], ["row1", "row2"], ["cancel"]);
    expect(order).toEqual(["save", "row1", "row2", "cancel"]);
    expect(isLogicalOrder(ADMIN_SHELL_ORDER, [...ADMIN_SHELL_ORDER])).toBe(true);
  });
});

describe("2338 visible focus", () => {
  it("global.css styles focus-visible on admin controls", () => {
    const global = readFileSync(join(stylesRoot, "global.css"), "utf8");
    expect(global).toContain(":focus-visible");
    expect(global).toContain("var(--focus-ring)");
    expect(global).toContain('[role="menuitem"]:focus-visible');
    const tokens = readFileSync(join(stylesRoot, "tokens.css"), "utf8");
    expect(tokens).toContain("--focus-ring-width");
  });
});

describe("2339 reduced motion", () => {
  it("disables decorative motion but retains state feedback", () => {
    expect(shouldAnimate("canvas_zoom", true)).toBe(false);
    expect(durationMs("score_reveal", true)).toBe(0);
    expect(retainsStateFeedback("loading_transition")).toBe(true);
    expect(shouldAnimate("result_animation", false)).toBe(true);
  });

  it("css prefers-reduced-motion is present", () => {
    const global = readFileSync(join(stylesRoot, "global.css"), "utf8");
    expect(global).toContain("prefers-reduced-motion");
  });
});

describe("2340 non-colour status", () => {
  it("every status has icon and text", () => {
    expect(allProvideNonColorCue()).toBe(true);
    expect(presentation("error").iconToken).toBeTruthy();
    expect(presentation("connection_poor").textLabelKey).toBeTruthy();
  });
});

describe("2341 contrast tokens", () => {
  it("required pairs meet WCAG AA intent", () => {
    expect(REQUIRED_PAIRS.length).toBeGreaterThan(0);
    for (const result of verifyAllPairs()) {
      expect(result.ok).toBe(true);
      expect(result.ratio).toBeGreaterThan(1);
    }
    expect(meetsAa).toBeTypeOf("function");
  });
});
