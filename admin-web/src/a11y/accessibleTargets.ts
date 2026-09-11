/**
 * Accessible control target sizes (ticket 2336).
 * Android: 48 dp; admin-web: 44 CSS px minimum (WCAG 2.2 target-size intent).
 */
export const MIN_ANDROID_TOUCH_DP = 48;
export const MIN_ADMIN_TARGET_CSS_PX = 44;

export function meetsAndroidMinimum(widthDp: number, heightDp: number): boolean {
  return widthDp >= MIN_ANDROID_TOUCH_DP && heightDp >= MIN_ANDROID_TOUCH_DP;
}

export function meetsAdminWebMinimum(widthPx: number, heightPx: number): boolean {
  return widthPx >= MIN_ADMIN_TARGET_CSS_PX && heightPx >= MIN_ADMIN_TARGET_CSS_PX;
}
