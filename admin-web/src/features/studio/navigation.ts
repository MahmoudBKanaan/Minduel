import type {AdminPermission} from "../../api/admin-generated";
import type {NavGroup, Role} from "./types";

export const routePermissions = {
  content: ["CONTENT_READ"],
  moderation: ["MODERATION_READ"],
  privacy: ["PRIVACY_READ"],
  support: ["SUPPORT_READ"],
  system: ["CONFIGURATION_READ"],
  audit: ["AUDIT_READ"],
  release: ["RELEASE_EVIDENCE_READ"],
  overview: ["OPERATIONS_READ"],
  console: [
    "CONTENT_READ",
    "CONTENT_AUTHOR",
    "CONTENT_APPROVE",
    "CONTENT_PUBLISH",
    "MODERATION_READ",
    "MODERATION_INVESTIGATE",
    "MODERATION_SANCTION",
    "APPEAL_DECIDE",
    "PRIVACY_READ",
    "PRIVACY_WRITE",
    "SUPPORT_READ",
    "SUPPORT_WRITE",
    "CONFIGURATION_READ",
    "CONFIGURATION_WRITE",
    "OPERATIONS_READ",
    "OPERATIONS_WRITE",
    "AUDIT_READ",
    "RELEASE_EVIDENCE_READ",
    "ACCESS_REVIEW_WRITE",
    "RELEASE_EVIDENCE_WRITE",
  ],
} as const satisfies Readonly<Record<string, readonly AdminPermission[]>>;

export const navigation: readonly NavGroup[] = [
  {
    labelKey: "nav.overview",
    items: [
      {
        labelKey: "nav.overview",
        icon: "dashboard",
        path: "/overview",
        permissions: routePermissions.overview,
      },
      {
        labelKey: "nav.console",
        icon: "settings",
        path: "/operations/console",
        permissions: routePermissions.console,
      },
    ],
  },
  {
    labelKey: "nav.content",
    items: [
      {
        labelKey: "nav.competitions",
        icon: "trophy",
        path: "/content/competitions",
        permissions: routePermissions.content,
      },
      {
        labelKey: "nav.questions",
        icon: "review",
        path: "/content/questions",
        permissions: routePermissions.content,
      },
      {
        labelKey: "nav.assessment",
        icon: "assessment",
        path: "/content/assessment-pack",
        permissions: routePermissions.content,
      },
      {
        labelKey: "nav.review",
        icon: "review",
        path: "/content/review",
        permissions: routePermissions.content,
      },
    ],
  },
  {
    labelKey: "nav.moderation",
    items: [
      {
        labelKey: "nav.reports",
        icon: "shield",
        path: "/moderation/reports",
        permissions: routePermissions.moderation,
      },
      {
        labelKey: "nav.appeals",
        icon: "appeal",
        path: "/moderation/appeals",
        permissions: routePermissions.moderation,
      },
    ],
  },
  {
    labelKey: "nav.privacy",
    items: [
      {
        labelKey: "nav.requests",
        icon: "privacy",
        path: "/privacy/requests",
        permissions: routePermissions.privacy,
      },
      {
        labelKey: "nav.holds",
        icon: "hold",
        path: "/privacy/legal-holds",
        permissions: routePermissions.privacy,
      },
    ],
  },
  {
    labelKey: "nav.support",
    items: [
      {
        labelKey: "nav.lookup",
        icon: "support",
        path: "/support/accounts",
        permissions: routePermissions.support,
      },
    ],
  },
  {
    labelKey: "nav.configuration",
    items: [
      {
        labelKey: "nav.flags",
        icon: "flag",
        path: "/configuration/feature-flags",
        permissions: routePermissions.system,
      },
      {
        labelKey: "nav.switches",
        icon: "power",
        path: "/configuration/kill-switches",
        permissions: routePermissions.system,
      },
      {
        labelKey: "nav.runtime",
        icon: "settings",
        path: "/configuration/runtime",
        permissions: routePermissions.system,
      },
      {
        labelKey: "nav.consentPolicies",
        icon: "privacy",
        path: "/configuration/consent-policies",
        permissions: routePermissions.system,
      },
    ],
  },
  {
    labelKey: "nav.assurance",
    items: [
      {labelKey: "nav.audit", icon: "audit", path: "/audit", permissions: routePermissions.audit},
      {
        labelKey: "nav.release",
        icon: "gate",
        path: "/release/gates",
        permissions: routePermissions.release,
      },
    ],
  },
];

export const allRoles: readonly Role[] = [
  "CONTENT_EDITOR",
  "CONTENT_REVIEWER",
  "MODERATOR",
  "TRUST_SAFETY_LEAD",
  "PRIVACY_OPERATOR",
  "SUPPORT_AGENT",
  "SYSTEM_ADMINISTRATOR",
  "SECURITY_AUDITOR",
];

export const roleLabels: Readonly<Record<Role, string>> = {
  CONTENT_EDITOR: "Content Editor",
  CONTENT_REVIEWER: "Content Reviewer",
  MODERATOR: "Moderator",
  TRUST_SAFETY_LEAD: "Trust & Safety Lead",
  PRIVACY_OPERATOR: "Privacy Operator",
  SUPPORT_AGENT: "Support Agent",
  SYSTEM_ADMINISTRATOR: "System Administrator",
  SECURITY_AUDITOR: "Security Auditor",
};
