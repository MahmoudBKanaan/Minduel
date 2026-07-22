import {execFileSync} from "node:child_process";

const output = execFileSync("git", ["status", "--porcelain", "--", "src/api/generated"], {
  encoding: "utf8",
}).trim();
if (output !== "") {
  throw new Error(`Generated OpenAPI client drift detected:\n${output}`);
}
