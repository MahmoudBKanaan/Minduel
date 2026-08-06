/**
 * Logical focus order for LTR EN and RTL AR admin shell (ticket 2337).
 */
export type LocaleDir = "ltr" | "rtl";

export function readingDirection(locale: "en" | "ar"): LocaleDir {
  return locale === "ar" ? "rtl" : "ltr";
}

/**
 * DOM order is logical start→end; do not reverse focus ids for RTL.
 */
export function orderedFocusIds(
  primaryActions: string[],
  contentItems: string[],
  secondaryActions: string[] = [],
): string[] {
  return [...primaryActions, ...contentItems, ...secondaryActions];
}

export const ADMIN_SHELL_ORDER = ["skip_to_main", "topbar", "nav", "main", "dialog"] as const;

export function isLogicalOrder(expected: readonly string[], actual: readonly string[]): boolean {
  if (expected.length !== actual.length) return false;
  return expected.every((id, i) => id === actual[i]);
}
