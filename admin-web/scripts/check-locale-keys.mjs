/**
 * Fail admin-web builds when production locale keys are missing (ticket 2319).
 * Compares en/ar namespaces under src/locales/ against production-keys.json.
 */
import {readFileSync, readdirSync, existsSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";

const root = join(dirname(fileURLToPath(import.meta.url)), "..");
const localesRoot = join(root, "src", "locales");
const manifestPath = join(localesRoot, "production-keys.json");

function loadJson(path) {
  return JSON.parse(readFileSync(path, "utf8"));
}

function flattenNamespace(dir, locale) {
  const base = join(dir, locale);
  if (!existsSync(base)) {
    throw new Error(`Missing locale directory: ${base}`);
  }
  const keys = new Map();
  for (const name of readdirSync(base)) {
    if (!name.endsWith(".json") || name === "production-keys.json") continue;
    const ns = name.replace(/\.json$/, "");
    const data = loadJson(join(base, name));
    if (typeof data !== "object" || data === null || Array.isArray(data)) {
      throw new Error(`Locale file must be a flat object: ${locale}/${name}`);
    }
    for (const [k, v] of Object.entries(data)) {
      // Namespace-local review metadata is intentionally repeated and is not
      // an application translation key.
      if (k.startsWith("_meta.")) continue;
      if (typeof v !== "string" || v.trim() === "") {
        throw new Error(`Empty or non-string value for ${locale}/${ns}:${k}`);
      }
      const semanticKey = k.replace(`.${locale}.`, ".");
      if (keys.has(semanticKey)) {
        throw new Error(`Duplicate key ${semanticKey} across namespaces (${locale})`);
      }
      keys.set(semanticKey, {namespace: ns, value: v});
    }
  }
  return keys;
}

function main() {
  const manifest = loadJson(manifestPath);
  const en = flattenNamespace(localesRoot, "en");
  const ar = flattenNamespace(localesRoot, "ar");

  const errors = [];
  for (const ns of manifest.namespaces || []) {
    for (const locale of ["en", "ar"]) {
      const file = join(localesRoot, locale, `${ns}.json`);
      if (!existsSync(file)) {
        errors.push(`Missing namespace file: ${locale}/${ns}.json`);
      }
    }
  }

  for (const key of manifest.required_keys || []) {
    if (!en.has(key)) errors.push(`Missing EN production key: ${key}`);
    if (!ar.has(key)) errors.push(`Missing AR production key: ${key}`);
  }

  // Full key parity between en and ar
  const enKeys = new Set(en.keys());
  const arKeys = new Set(ar.keys());
  for (const k of enKeys) {
    if (!arKeys.has(k)) errors.push(`Key present in en but missing in ar: ${k}`);
  }
  for (const k of arKeys) {
    if (!enKeys.has(k)) errors.push(`Key present in ar but missing in en: ${k}`);
  }

  if (errors.length) {
    console.error("Locale key check failed (ticket 2319):");
    for (const e of errors) console.error(" -", e);
    process.exit(1);
  }

  console.log(
    JSON.stringify(
      {
        ok: true,
        ticket: "2319",
        enKeys: enKeys.size,
        arKeys: arKeys.size,
        required: (manifest.required_keys || []).length,
      },
      null,
      2,
    ),
  );
}

main();
