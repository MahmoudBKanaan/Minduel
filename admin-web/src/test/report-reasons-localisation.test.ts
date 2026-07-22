import {readFileSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";
import {describe, expect, it} from "vitest";
import ar from "../i18n/ar/safety.json";
import en from "../i18n/en/safety.json";

const here = dirname(fileURLToPath(import.meta.url));

const CODES = [
  "HARASSMENT",
  "HATE",
  "THREAT",
  "SEXUAL_CONTENT",
  "PERSONAL_DATA",
  "SPAM",
  "IMPERSONATION",
  "SELF_HARM_RISK",
  "ILLEGAL_ACTIVITY",
  "OTHER",
] as const;

describe("report reasons i18n (1384–1393)", () => {
  it("defines full English catalogue pending Trust and Safety approval", () => {
    expect(en["_meta.productionActivation"]).toBe("PENDING_TRUST_AND_SAFETY_APPROVAL");
    expect(en["safety.report.reason.en.harassment"]).toBe("Harassment");
    expect(en["safety.report.reason.en.spam"]).toBe("Spam");
    expect(en["safety.report.reason.en.impersonation"]).toBe("Impersonation");
    expect(en["safety.report.reason.en.self_harm_risk"]).toBe("Self-harm risk");
    expect(en["safety.report.reason.en.illegal_activity"]).toBe("Illegal activity");
    expect(en["safety.report.reason.en.other"]).toBe("Other");
  });

  it("defines full Arabic catalogue with pending professional review and T&S gate", () => {
    expect(ar["_meta.productionActivation"]).toBe("PENDING_TRUST_AND_SAFETY_APPROVAL");
    expect(ar["_meta.arabicCopyStatus"]).toBe("PENDING_PROFESSIONAL_REVIEW");
    expect(ar["safety.report.reason.ar.spam"]).toBe("رسائل مزعجة");
    expect(ar["safety.report.reason.ar.impersonation"]).toBe("انتحال شخصية");
    expect(ar["safety.report.reason.ar.self_harm_risk"]).toBe("خطر إيذاء النفس");
    expect(ar["safety.report.reason.ar.illegal_activity"]).toBe("نشاط غير قانوني");
    expect(ar["safety.report.reason.ar.other"]).toBe("أخرى");
  });

  it("keeps stable codes aligned with backend ReportReason", () => {
    for (const code of CODES) {
      expect(en[`safety.report.reason.code.${code}`]).toBe(code);
      expect(ar[`safety.report.reason.code.${code}`]).toBe(code);
    }
  });

  it("source files exist", () => {
    expect(readFileSync(join(here, "../i18n/en/safety.json"), "utf8")).toContain("SELF_HARM_RISK");
    expect(readFileSync(join(here, "../i18n/ar/safety.json"), "utf8")).toContain(
      "PENDING_TRUST_AND_SAFETY_APPROVAL",
    );
  });
});
