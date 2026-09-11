import type {AdminPermission} from "../../api/admin-generated";

export type Locale = "en" | "ar";

export type Role =
  | "CONTENT_EDITOR"
  | "CONTENT_REVIEWER"
  | "MODERATOR"
  | "TRUST_SAFETY_LEAD"
  | "PRIVACY_OPERATOR"
  | "SUPPORT_AGENT"
  | "SYSTEM_ADMINISTRATOR"
  | "SECURITY_AUDITOR";

export type Environment = "STAGING" | "PRODUCTION";

export type PreviewState = "normal" | "loading" | "empty" | "error" | "forbidden" | "stale";

export type Tone = "neutral" | "positive" | "warning" | "critical" | "info" | "violet";

export interface NavItem {
  readonly labelKey: string;
  readonly icon: string;
  readonly path: string;
  readonly permissions: readonly AdminPermission[];
}

export interface NavGroup {
  readonly labelKey: string;
  readonly items: readonly NavItem[];
}

export interface ToastMessage {
  readonly id: number;
  readonly title: string;
  readonly message: string;
  readonly tone: Tone;
}
