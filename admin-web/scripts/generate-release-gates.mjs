import {createHash} from "node:crypto";
import {readFileSync, writeFileSync, mkdirSync} from "node:fs";
import {fileURLToPath} from "node:url";
import {dirname, resolve} from "node:path";

// This deliberately reads only the controlled release-manifest fields needed by the portal.
// Reject changed field syntax instead of silently publishing an incorrect approval status.
const root = resolve(dirname(fileURLToPath(import.meta.url)), "../..");
const source = readFileSync(resolve(root, "docs/release/release-gates.yaml"), "utf8");
const status = /^overall_status: "(NOT_READY|READY)"$/m.exec(source)?.[1];
const gates = [
  ...source.matchAll(/^ {2}- id: "([^"]+)"\r?\n([\s\S]*?)(?=^ {2}- id:|$(?![\s\S]))/gm),
].map((match) => {
  const body = match[2];
  const requiredEvidence = /^ {4}required_evidence: (".*")$/m.exec(body)?.[1];
  const applicable = /^ {4}applicable: (true|false)$/m.exec(body)?.[1];
  const evidence = /^ {4}evidence_paths: (\[.*\])$/m.exec(body)?.[1];
  const approvers = /^ {4}approver_identities: (\[.*\])$/m.exec(body)?.[1];
  if (!requiredEvidence || !applicable || !evidence || !approvers)
    throw new Error(`Review release-manifest reader for gate ${match[1]}`);
  return {
    id: match[1],
    requiredEvidence: JSON.parse(requiredEvidence),
    applicable: applicable === "true",
    evidencePaths: JSON.parse(evidence),
    approverIdentities: JSON.parse(approvers),
  };
});
if (!status || gates.length !== 12) throw new Error("Expected all twelve controlled release gates");
const data = `${JSON.stringify({source: "docs/release/release-gates.yaml", sourceSha256: createHash("sha256").update(source).digest("hex"), status, gates}, null, 2)}\n`;
const destination = resolve(root, "admin-web/src/generated/release-gates.json");
if (process.argv.includes("--check")) {
  if (readFileSync(destination, "utf8") !== data)
    throw new Error("Release gate snapshot is stale. Run pnpm release-gates:generate.");
} else {
  mkdirSync(dirname(destination), {recursive: true});
  writeFileSync(destination, data);
}
