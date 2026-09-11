/**
 * WCAG 2.2 AA contrast helpers aligned with design tokens (ticket 2341).
 */
export interface Rgb {
  r: number;
  g: number;
  b: number;
  name: string;
}

export const TOKENS = {
  onBackground: {name: "on_background", r: 32, g: 31, b: 37},
  background: {name: "background", r: 248, g: 247, b: 252},
  onSurface: {name: "on_surface", r: 32, g: 31, b: 37},
  surface: {name: "surface", r: 255, g: 255, b: 255},
  onPrimary: {name: "on_primary", r: 255, g: 255, b: 255},
  primary: {name: "primary", r: 91, g: 63, b: 214},
  onError: {name: "on_error", r: 255, g: 255, b: 255},
  error: {name: "error", r: 179, g: 38, b: 30},
  focusRing: {name: "focus_ring", r: 47, g: 111, b: 237},
  disabledFg: {name: "disabled_fg", r: 120, g: 118, b: 128},
  disabledBg: {name: "disabled_bg", r: 232, g: 229, b: 238},
} as const satisfies Record<string, Rgb>;

export type ContrastRole = "normalText" | "largeText" | "control" | "focus" | "disabled" | "error";

export function aaMinimum(role: ContrastRole): number {
  switch (role) {
    case "normalText":
    case "error":
      return 4.5;
    case "largeText":
    case "control":
    case "focus":
      return 3;
    case "disabled":
      return 2.5;
  }
}

function channel(c: number): number {
  const s = c / 255;
  return s <= 0.03928 ? s / 12.92 : Math.pow((s + 0.055) / 1.055, 2.4);
}

export function relativeLuminance(token: Rgb): number {
  const r = channel(token.r);
  const g = channel(token.g);
  const b = channel(token.b);
  return 0.2126 * r + 0.7152 * g + 0.0722 * b;
}

export function contrastRatio(fg: Rgb, bg: Rgb): number {
  const l1 = relativeLuminance(fg);
  const l2 = relativeLuminance(bg);
  const lighter = Math.max(l1, l2);
  const darker = Math.min(l1, l2);
  return (lighter + 0.05) / (darker + 0.05);
}

export function meetsAa(fg: Rgb, bg: Rgb, role: ContrastRole): boolean {
  return contrastRatio(fg, bg) + 1e-9 >= aaMinimum(role);
}

export const REQUIRED_PAIRS: {fg: Rgb; bg: Rgb; role: ContrastRole}[] = [
  {fg: TOKENS.onBackground, bg: TOKENS.background, role: "normalText"},
  {fg: TOKENS.onSurface, bg: TOKENS.surface, role: "normalText"},
  {fg: TOKENS.onPrimary, bg: TOKENS.primary, role: "control"},
  {fg: TOKENS.focusRing, bg: TOKENS.surface, role: "focus"},
  {fg: TOKENS.disabledFg, bg: TOKENS.disabledBg, role: "disabled"},
  {fg: TOKENS.onError, bg: TOKENS.error, role: "error"},
  {fg: TOKENS.error, bg: TOKENS.surface, role: "error"},
];

export function verifyAllPairs(): {role: ContrastRole; ratio: number; ok: boolean}[] {
  return REQUIRED_PAIRS.map((p) => {
    const ratio = contrastRatio(p.fg, p.bg);
    return {role: p.role, ratio, ok: meetsAa(p.fg, p.bg, p.role)};
  });
}
