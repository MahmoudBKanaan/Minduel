import {readFileSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";
import {describe, expect, it} from "vitest";
import ar from "../i18n/ar/progression.json";
import en from "../i18n/en/progression.json";

const here = dirname(fileURLToPath(import.meta.url));

describe("progression titles i18n (1328–1346)", () => {
  it("defines English labels for indices 0–9", () => {
    expect(en["progression.title.en.starter"]).toBe("Starter");
    expect(en["progression.title.en.explorer"]).toBe("Explorer");
    expect(en["progression.title.en.conversationalist"]).toBe("Conversationalist");
    expect(en["progression.title.en.challenger"]).toBe("Challenger");
    expect(en["progression.title.en.thinker"]).toBe("Thinker");
    expect(en["progression.title.en.strategist"]).toBe("Strategist");
    expect(en["progression.title.en.scholar"]).toBe("Scholar");
    expect(en["progression.title.en.expert.player"]).toBe("Expert Player");
    expect(en["progression.title.en.champion"]).toBe("Champion");
    expect(en["progression.title.en.master.player"]).toBe("Master Player");
    expect(en["progression.title.band.0.experience"]).toBe("0.00–99.99");
    expect(en["progression.title.band.1.experience"]).toBe("100.00–199.99");
    expect(en["progression.title.band.2.experience"]).toBe("200.00–299.99");
    expect(en["progression.title.band.3.experience"]).toBe("300.00–399.99");
    expect(en["progression.title.band.4.experience"]).toBe("400.00–499.99");
    expect(en["progression.title.band.5.experience"]).toBe("500.00–599.99");
    expect(en["progression.title.band.6.experience"]).toBe("600.00–699.99");
    expect(en["progression.title.band.7.experience"]).toBe("700.00–799.99");
    expect(en["progression.title.band.8.experience"]).toBe("800.00–899.99");
    expect(en["progression.title.band.9.experience"]).toBe("900.00–1000.00");
  });

  it("defines Arabic labels for indices 0–9 and marks pending professional review", () => {
    expect(ar["progression.title.ar.starter"]).toBe("مبتدئ");
    expect(ar["progression.title.ar.explorer"]).toBe("مستكشف");
    expect(ar["progression.title.ar.conversationalist"]).toBe("محاور");
    expect(ar["progression.title.ar.challenger"]).toBe("متحدٍ");
    expect(ar["progression.title.ar.thinker"]).toBe("مفكر");
    expect(ar["progression.title.ar.strategist"]).toBe("استراتيجي");
    expect(ar["progression.title.ar.scholar"]).toBe("باحث");
    expect(ar["progression.title.ar.expert.player"]).toBe("لاعب خبير");
    expect(ar["progression.title.ar.champion"]).toBe("بطل");
    expect(ar["progression.title.ar.master.player"]).toBe("اللاعب المتمكن");
    expect(ar["_meta.arabicCopyStatus"]).toBe("PENDING_PROFESSIONAL_REVIEW");
    expect(ar["_meta.arabicCopyNote"]).toMatch(/professional review/i);
    expect(ar["progression.title.band.0.experience"]).toBe("0.00–99.99");
    expect(ar["progression.title.band.1.experience"]).toBe("100.00–199.99");
    expect(ar["progression.title.band.2.experience"]).toBe("200.00–299.99");
    expect(ar["progression.title.band.3.experience"]).toBe("300.00–399.99");
    expect(ar["progression.title.band.4.experience"]).toBe("400.00–499.99");
    expect(ar["progression.title.band.5.experience"]).toBe("500.00–599.99");
    expect(ar["progression.title.band.6.experience"]).toBe("600.00–699.99");
    expect(ar["progression.title.band.7.experience"]).toBe("700.00–799.99");
    expect(ar["progression.title.band.8.experience"]).toBe("800.00–899.99");
    expect(ar["progression.title.band.9.experience"]).toBe("900.00–1000.00");
  });

  it("keeps English and Arabic key namespaces aligned with TitleService", () => {
    const enKeys = Object.keys(en).filter((k) => k.startsWith("progression.title.en."));
    const arKeys = Object.keys(ar).filter((k) => k.startsWith("progression.title.ar."));
    expect(enKeys).toEqual([
      "progression.title.en.starter",
      "progression.title.en.explorer",
      "progression.title.en.conversationalist",
      "progression.title.en.challenger",
      "progression.title.en.thinker",
      "progression.title.en.strategist",
      "progression.title.en.scholar",
      "progression.title.en.expert.player",
      "progression.title.en.champion",
      "progression.title.en.master.player",
    ]);
    expect(arKeys).toEqual([
      "progression.title.ar.starter",
      "progression.title.ar.explorer",
      "progression.title.ar.conversationalist",
      "progression.title.ar.challenger",
      "progression.title.ar.thinker",
      "progression.title.ar.strategist",
      "progression.title.ar.scholar",
      "progression.title.ar.expert.player",
      "progression.title.ar.champion",
      "progression.title.ar.master.player",
    ]);
  });

  it("source files exist under admin i18n tree", () => {
    const enPath = join(here, "../i18n/en/progression.json");
    const arPath = join(here, "../i18n/ar/progression.json");
    expect(readFileSync(enPath, "utf8")).toContain("Master Player");
    expect(readFileSync(arPath, "utf8")).toContain("PENDING_PROFESSIONAL_REVIEW");
  });
});
