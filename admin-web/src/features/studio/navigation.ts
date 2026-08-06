import type {NavGroup, Role} from "./types";

export const routeRoles = {
  content: ["CONTENT_EDITOR", "CONTENT_REVIEWER"],
  moderation: ["MODERATOR", "TRUST_SAFETY_LEAD"],
  privacy: ["PRIVACY_OPERATOR"],
  support: ["SUPPORT_AGENT", "SYSTEM_ADMINISTRATOR"],
  system: ["SYSTEM_ADMINISTRATOR"],
  audit: ["SECURITY_AUDITOR", "SYSTEM_ADMINISTRATOR"],
  overview: [
    "CONTENT_REVIEWER",
    "TRUST_SAFETY_LEAD",
    "PRIVACY_OPERATOR",
    "SYSTEM_ADMINISTRATOR",
    "SECURITY_AUDITOR",
  ],
} as const satisfies Readonly<Record<string, readonly Role[]>>;

export const navigation: readonly NavGroup[] = [
  {
    labelKey: "nav.overview",
    items: [
      {labelKey: "nav.overview", icon: "dashboard", path: "/overview", roles: routeRoles.overview},
    ],
  },
  {
    labelKey: "nav.content",
    items: [
      {
        labelKey: "nav.competitions",
        icon: "trophy",
        path: "/content/competitions",
        roles: routeRoles.content,
      },
      {
        labelKey: "nav.assessment",
        icon: "assessment",
        path: "/content/assessment-pack",
        roles: routeRoles.content,
      },
      {
        labelKey: "nav.review",
        icon: "review",
        path: "/content/review",
        roles: routeRoles.content,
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
        roles: routeRoles.moderation,
      },
      {
        labelKey: "nav.appeals",
        icon: "appeal",
        path: "/moderation/appeals",
        roles: routeRoles.moderation,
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
        roles: routeRoles.privacy,
      },
      {
        labelKey: "nav.holds",
        icon: "hold",
        path: "/privacy/legal-holds",
        roles: routeRoles.privacy,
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
        roles: routeRoles.support,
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
        roles: routeRoles.system,
      },
      {
        labelKey: "nav.switches",
        icon: "power",
        path: "/configuration/kill-switches",
        roles: routeRoles.system,
      },
      {
        labelKey: "nav.runtime",
        icon: "settings",
        path: "/configuration/runtime",
        roles: routeRoles.system,
      },
    ],
  },
  {
    labelKey: "nav.assurance",
    items: [
      {labelKey: "nav.audit", icon: "audit", path: "/audit", roles: routeRoles.audit},
      {labelKey: "nav.release", icon: "gate", path: "/release/gates", roles: routeRoles.audit},
      {
        labelKey: "nav.evidence",
        icon: "evidence",
        path: "/release/evidence/RC-2026.07.22",
        roles: routeRoles.audit,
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
