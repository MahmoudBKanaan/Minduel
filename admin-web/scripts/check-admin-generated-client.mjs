import {createHash} from "node:crypto";
import {readFileSync} from "node:fs";
import {dirname, resolve} from "node:path";
import {fileURLToPath} from "node:url";

const repositoryRoot = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const contractText = readFileSync(
  resolve(repositoryRoot, "contracts/openapi/minduel-admin-v1.yaml"),
  "utf8",
);
const clientText = readFileSync(
  resolve(repositoryRoot, "admin-web/src/api/admin-generated/client.ts"),
  "utf8",
);
const digest = createHash("sha256").update(contractText).digest("hex");
const marker = clientText.match(/^\/\/ Contract-SHA256: ([0-9a-f]{64})$/m)?.[1];
if (marker !== digest) throw new Error(`Admin client drift: ${marker ?? "missing"} != ${digest}`);

const contractOperations = new Set(
  [...contractText.matchAll(/^\s+operationId: (\w+)$/gm)].map((match) => match[1]),
);
const definitions = clientText.match(
  /export const operationDefinitions = \{([\s\S]+?)\n\} as const;/,
)?.[1];
if (!definitions) throw new Error("Admin operation definitions are missing.");
const clientOperations = new Set(
  [...definitions.matchAll(/^\s+(\w+):\s*\{/gm)].map((match) => match[1]),
);
const missing = [...contractOperations].filter((operation) => !clientOperations.has(operation));
const stale = [...clientOperations].filter((operation) => !contractOperations.has(operation));
if (missing.length || stale.length)
  throw new Error(`Admin operation drift; missing=${missing} stale=${stale}`);
console.log(`Verified ${clientOperations.size} typed admin operations against the contract.`);
