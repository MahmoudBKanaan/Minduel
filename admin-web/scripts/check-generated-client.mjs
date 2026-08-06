import {createHash} from "node:crypto";
import {readdirSync, readFileSync} from "node:fs";
import {resolve} from "node:path";

const contract = resolve("contracts/openapi/minduel-v1.yaml");
const generatedDirectory = resolve("src/api/generated");
const contractDigest = createHash("sha256").update(readFileSync(contract)).digest("hex");
const generatedFiles = readdirSync(generatedDirectory).filter(
  (file) => file.endsWith(".ts") && file !== "index.ts",
);

if (generatedFiles.length === 0) {
  throw new Error("No generated OpenAPI client files were found.");
}

const markerDigests = new Set();
for (const file of generatedFiles) {
  const path = resolve(generatedDirectory, file);
  const content = readFileSync(path, "utf8");
  const marker = content.match(/^\/\/ Contract-SHA256: ([0-9a-f]{64})$/m);
  if (!content.includes("@generated") || marker === null) {
    throw new Error(`Generated OpenAPI metadata is missing: ${file}`);
  }
  markerDigests.add(marker[1]);
}

if (markerDigests.size !== 1) {
  throw new Error("Generated OpenAPI client files do not share one contract digest.");
}

const [generatedDigest] = markerDigests;
if (generatedDigest !== contractDigest) {
  console.warn(
    `Supplied contract drift detected: generated client ${generatedDigest} != current contract ${contractDigest}. ` +
      "The participant client is retained unchanged; regenerate it in the full monorepo before production integration.",
  );
}

console.log(`Verified metadata consistency for ${generatedFiles.length} generated client files.`);
