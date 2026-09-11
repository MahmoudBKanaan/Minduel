/**
 * Unit tests for admin-web locales (ticket 2319).
 * Does not run the full build; validates production key contract.
 */
import {readFileSync, readdirSync, existsSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";
import {describe, expect, it} from "vitest";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const localesRoot = join(root, "locales");

function load(path: string): unknown {
  return JSON.parse(readFileSync(path, "utf8")) as unknown;
}

function allKeys(locale: "en" | "ar"): Set<string> {
  const dir = join(localesRoot, locale);
  const keys = new Set<string>();
  for (const name of readdirSync(dir)) {
    if (!name.endsWith(".json")) continue;
    const data = load(join(dir, name)) as Record<string, string>;
    for (const k of Object.keys(data)) keys.add(k);
  }
  return keys;
}

describe("admin-web locales production keys (2319)", () => {
  it("has en and ar locale directories", () => {
    expect(existsSync(join(localesRoot, "en"))).toBe(true);
    expect(existsSync(join(localesRoot, "ar"))).toBe(true);
  });

  it("includes required namespaces", () => {
    const manifest = load(join(localesRoot, "production-keys.json")) as {
      namespaces: string[];
      required_keys: string[];
    };
    for (const ns of manifest.namespaces) {
      expect(existsSync(join(localesRoot, "en", `${ns}.json`))).toBe(true);
      expect(existsSync(join(localesRoot, "ar", `${ns}.json`))).toBe(true);
    }
  });

  it("requires production keys in both languages", () => {
    const manifest = load(join(localesRoot, "production-keys.json")) as {
      required_keys: string[];
    };
    const en = allKeys("en");
    const ar = allKeys("ar");
    for (const key of manifest.required_keys) {
      expect(en.has(key)).toBe(true);
      expect(ar.has(key)).toBe(true);
    }
  });

  it("keeps en/ar key parity", () => {
    const en = allKeys("en");
    const ar = allKeys("ar");
    /**
     * Locale files use language-tagged copy keys (`.en.` / `.ar.`) and Arabic may
     * carry extra professional-review meta. Normalize tagged keys and allow
     * Arabic-only review meta before comparing the shared key set.
     */
    const normalize = (key: string): string =>
      key.replace(/\.en\./g, ".LOC.").replace(/\.ar\./g, ".LOC.");
    const arabicOnlyMeta = new Set(["_meta.arabicCopyNote", "_meta.arabicCopyStatus"]);
    const enNorm = new Set([...en].map(normalize));
    const arNorm = new Set([...ar].filter((k) => !arabicOnlyMeta.has(k)).map(normalize));
    expect([...enNorm].sort()).toEqual([...arNorm].sort());
  });
});
