/**
 * Keyboard-only administration workflows (ticket 2347 / KB §34 / §25).
 * Each step is a focusable control id or key chord; no pointer required.
 */
export type KeyChord =
  "Tab" | "Shift+Tab" | "Enter" | "Space" | "Escape" | "ArrowDown" | "ArrowUp" | "Home" | "End";

export interface KeyboardStep {
  readonly id: string;
  readonly action: KeyChord | "focus";
  readonly target: string;
  readonly description: string;
}

export interface AdminKeyboardWorkflow {
  readonly id: string;
  readonly name: string;
  readonly path: string;
  readonly roles: readonly string[];
  readonly steps: readonly KeyboardStep[];
}

export const ADMIN_KEYBOARD_WORKFLOWS: readonly AdminKeyboardWorkflow[] = [
  {
    id: "auth-login-mfa",
    name: "Authenticate via SSO and MFA",
    path: "/login",
    roles: ["SYSTEM_ADMINISTRATOR"],
    steps: [
      {id: "1", action: "Tab", target: "sso-continue", description: "Focus SSO"},
      {id: "2", action: "Enter", target: "sso-continue", description: "Begin SSO"},
      {id: "3", action: "Tab", target: "mfa-verify", description: "Focus MFA"},
      {id: "4", action: "Enter", target: "mfa-verify", description: "Complete MFA"},
    ],
  },
  {
    id: "ops-overview",
    name: "Open operations overview",
    path: "/overview",
    roles: ["SYSTEM_ADMINISTRATOR", "TRUST_SAFETY_LEAD"],
    steps: [
      {id: "1", action: "Tab", target: "skip_to_main", description: "Skip link"},
      {id: "2", action: "Enter", target: "skip_to_main", description: "Jump main"},
      {id: "3", action: "Tab", target: "nav-overview", description: "Nav overview"},
      {id: "4", action: "Enter", target: "nav-overview", description: "Open overview"},
    ],
  },
  {
    id: "content-competitions",
    name: "Browse and open competition editor",
    path: "/content/competitions",
    roles: ["CONTENT_EDITOR", "CONTENT_REVIEWER"],
    steps: [
      {id: "1", action: "Tab", target: "nav-competitions", description: "Focus competitions nav"},
      {id: "2", action: "Enter", target: "nav-competitions", description: "Open list"},
      {id: "3", action: "Tab", target: "competition-row-0", description: "First row"},
      {id: "4", action: "Enter", target: "competition-row-0", description: "Open editor"},
    ],
  },
  {
    id: "content-review",
    name: "Content review queue",
    path: "/content/review",
    roles: ["CONTENT_REVIEWER"],
    steps: [
      {id: "1", action: "Tab", target: "nav-review", description: "Focus review"},
      {id: "2", action: "Enter", target: "nav-review", description: "Open review"},
      {id: "3", action: "Tab", target: "review-item-0", description: "First item"},
      {id: "4", action: "Enter", target: "review-item-0", description: "Open item"},
    ],
  },
  {
    id: "moderation-report-case",
    name: "Moderation report to case",
    path: "/moderation/reports",
    roles: ["MODERATOR", "TRUST_SAFETY_LEAD"],
    steps: [
      {id: "1", action: "Tab", target: "nav-reports", description: "Focus reports"},
      {id: "2", action: "Enter", target: "nav-reports", description: "Open reports"},
      {id: "3", action: "Tab", target: "report-row-0", description: "First report"},
      {id: "4", action: "Enter", target: "report-row-0", description: "Open case"},
      {id: "5", action: "Tab", target: "case-action", description: "Action control"},
      {id: "6", action: "Enter", target: "case-action", description: "Apply action"},
    ],
  },
  {
    id: "moderation-appeals",
    name: "Appeals queue",
    path: "/moderation/appeals",
    roles: ["MODERATOR", "TRUST_SAFETY_LEAD"],
    steps: [
      {id: "1", action: "Tab", target: "nav-appeals", description: "Focus appeals"},
      {id: "2", action: "Enter", target: "nav-appeals", description: "Open appeals"},
      {id: "3", action: "Tab", target: "appeal-row-0", description: "First appeal"},
      {id: "4", action: "Enter", target: "appeal-row-0", description: "Open appeal"},
    ],
  },
  {
    id: "privacy-export",
    name: "Privacy export request",
    path: "/privacy/requests",
    roles: ["PRIVACY_OPERATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-privacy-requests", description: "Focus privacy"},
      {id: "2", action: "Enter", target: "nav-privacy-requests", description: "Open requests"},
      {id: "3", action: "Tab", target: "export-row-0", description: "Export row"},
      {id: "4", action: "Enter", target: "export-row-0", description: "Open export"},
    ],
  },
  {
    id: "privacy-deletion",
    name: "Privacy deletion request",
    path: "/privacy/requests",
    roles: ["PRIVACY_OPERATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-privacy-requests", description: "Focus privacy"},
      {id: "2", action: "Enter", target: "nav-privacy-requests", description: "Open requests"},
      {id: "3", action: "Tab", target: "deletion-row-0", description: "Deletion row"},
      {id: "4", action: "Enter", target: "deletion-row-0", description: "Open deletion"},
    ],
  },
  {
    id: "privacy-legal-hold",
    name: "Legal holds",
    path: "/privacy/legal-holds",
    roles: ["PRIVACY_OPERATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-holds", description: "Focus holds"},
      {id: "2", action: "Enter", target: "nav-holds", description: "Open holds"},
      {id: "3", action: "Tab", target: "hold-create", description: "Create hold"},
      {id: "4", action: "Enter", target: "hold-create", description: "Open create"},
      {id: "5", action: "Escape", target: "dialog", description: "Dismiss dialog"},
    ],
  },
  {
    id: "support-account-lookup",
    name: "Support account lookup",
    path: "/support/accounts",
    roles: ["SUPPORT_AGENT", "SYSTEM_ADMINISTRATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-lookup", description: "Focus lookup"},
      {id: "2", action: "Enter", target: "nav-lookup", description: "Open lookup"},
      {id: "3", action: "Tab", target: "account-search", description: "Search field"},
      {id: "4", action: "Enter", target: "account-search", description: "Submit search"},
    ],
  },
  {
    id: "config-feature-flags",
    name: "Feature flags configuration",
    path: "/configuration/feature-flags",
    roles: ["SYSTEM_ADMINISTRATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-flags", description: "Focus flags"},
      {id: "2", action: "Enter", target: "nav-flags", description: "Open flags"},
      {id: "3", action: "Tab", target: "flag-0", description: "First flag"},
      {id: "4", action: "Enter", target: "flag-0", description: "Edit flag"},
      {id: "5", action: "Escape", target: "dialog", description: "Close editor"},
    ],
  },
  {
    id: "config-kill-switches",
    name: "Kill switches",
    path: "/configuration/kill-switches",
    roles: ["SYSTEM_ADMINISTRATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-switches", description: "Focus switches"},
      {id: "2", action: "Enter", target: "nav-switches", description: "Open switches"},
      {id: "3", action: "Tab", target: "switch-0", description: "First switch"},
      {id: "4", action: "Space", target: "switch-0", description: "Toggle focus"},
    ],
  },
  {
    id: "audit-search-detail",
    name: "Audit search and detail",
    path: "/audit",
    roles: ["SECURITY_AUDITOR", "SYSTEM_ADMINISTRATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-audit", description: "Focus audit"},
      {id: "2", action: "Enter", target: "nav-audit", description: "Open audit"},
      {id: "3", action: "Tab", target: "audit-search", description: "Search"},
      {id: "4", action: "Enter", target: "audit-search", description: "Run search"},
      {id: "5", action: "Tab", target: "audit-row-0", description: "First event"},
      {id: "6", action: "Enter", target: "audit-row-0", description: "Open detail"},
    ],
  },
  {
    id: "release-gates",
    name: "Release gates review",
    path: "/release/gates",
    roles: ["SECURITY_AUDITOR", "SYSTEM_ADMINISTRATOR"],
    steps: [
      {id: "1", action: "Tab", target: "nav-release", description: "Focus release"},
      {id: "2", action: "Enter", target: "nav-release", description: "Open gates"},
      {id: "3", action: "Tab", target: "gate-0", description: "First gate"},
      {id: "4", action: "Enter", target: "gate-0", description: "Inspect gate"},
    ],
  },
] as const;

/** Pointer-free: only Tab/Shift+Tab/Enter/Space/Escape/Arrows/Home/End/focus. */
const ALLOWED: ReadonlySet<string> = new Set([
  "Tab",
  "Shift+Tab",
  "Enter",
  "Space",
  "Escape",
  "ArrowDown",
  "ArrowUp",
  "Home",
  "End",
  "focus",
]);

export function isKeyboardOnlyWorkflow(workflow: AdminKeyboardWorkflow): boolean {
  return workflow.steps.every((s) => ALLOWED.has(s.action));
}

export function allWorkflowsKeyboardOnly(): boolean {
  return ADMIN_KEYBOARD_WORKFLOWS.every(isKeyboardOnlyWorkflow);
}

export function workflowIds(): string[] {
  return ADMIN_KEYBOARD_WORKFLOWS.map((w) => w.id);
}
