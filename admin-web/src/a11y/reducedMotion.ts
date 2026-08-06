/**
 * Reduced-motion policy for admin UI (ticket 2339).
 */
export type MotionKind =
  "canvas_zoom" | "score_reveal" | "result_animation" | "loading_transition" | "state_feedback";

export function shouldAnimate(
  kind: MotionKind,
  prefersReducedMotion: boolean,
  userReduceMotion = false,
): boolean {
  if (kind === "state_feedback") return false;
  if (prefersReducedMotion || userReduceMotion) return false;
  return true;
}

export function durationMs(
  kind: MotionKind,
  prefersReducedMotion: boolean,
  userReduceMotion = false,
): number {
  if (!shouldAnimate(kind, prefersReducedMotion, userReduceMotion)) return 0;
  switch (kind) {
    case "loading_transition":
      return 200;
    case "canvas_zoom":
      return 280;
    case "score_reveal":
      return 400;
    case "result_animation":
      return 500;
    case "state_feedback":
      return 0;
  }
}

export function retainsStateFeedback(kind: MotionKind): boolean {
  void kind;
  return true;
}
