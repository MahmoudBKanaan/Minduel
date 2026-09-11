/**
 * Ticket 2347 — keyboard-only tests for every administration workflow.
 */
import {describe, expect, it} from "vitest";
import {
  ADMIN_KEYBOARD_WORKFLOWS,
  allWorkflowsKeyboardOnly,
  isKeyboardOnlyWorkflow,
  workflowIds,
} from "../a11y/keyboardWorkflows";
import {ADMIN_SHELL_ORDER, isLogicalOrder, orderedFocusIds} from "../a11y/focusOrder";

describe("admin keyboard-only workflows (2347)", () => {
  it("covers core administration workflows", () => {
    const ids = workflowIds();
    expect(ids).toContain("auth-login-mfa");
    expect(ids).toContain("ops-overview");
    expect(ids).toContain("content-competitions");
    expect(ids).toContain("moderation-report-case");
    expect(ids).toContain("privacy-export");
    expect(ids).toContain("privacy-deletion");
    expect(ids).toContain("support-account-lookup");
    expect(ids).toContain("config-feature-flags");
    expect(ids).toContain("config-kill-switches");
    expect(ids).toContain("audit-search-detail");
    expect(ids).toContain("release-gates");
    expect(ADMIN_KEYBOARD_WORKFLOWS.length).toBeGreaterThanOrEqual(12);
  });

  it("every workflow is pointer-free", () => {
    expect(allWorkflowsKeyboardOnly()).toBe(true);
    for (const wf of ADMIN_KEYBOARD_WORKFLOWS) {
      expect(isKeyboardOnlyWorkflow(wf)).toBe(true);
      expect(wf.steps.length).toBeGreaterThan(0);
      for (const step of wf.steps) {
        expect(step.target.length).toBeGreaterThan(0);
        expect(step.description.length).toBeGreaterThan(0);
      }
    }
  });

  it("shell focus order remains logical for keyboard traversal", () => {
    expect(isLogicalOrder(ADMIN_SHELL_ORDER, [...ADMIN_SHELL_ORDER])).toBe(true);
    const order = orderedFocusIds(["primary"], ["content"], ["secondary"]);
    expect(order).toEqual(["primary", "content", "secondary"]);
  });

  it("each workflow has a path and role gate", () => {
    for (const wf of ADMIN_KEYBOARD_WORKFLOWS) {
      expect(wf.path.startsWith("/")).toBe(true);
      expect(wf.roles.length).toBeGreaterThan(0);
    }
  });
});
