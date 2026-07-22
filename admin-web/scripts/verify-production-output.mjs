import {readdirSync, readFileSync} from "node:fs";
import {join} from "node:path";

function files(directory) {
  return readdirSync(directory, {withFileTypes: true}).flatMap((entry) =>
    entry.isDirectory() ? files(join(directory, entry.name)) : [join(directory, entry.name)],
  );
}

const output = files("dist");
if (output.some((path) => path.endsWith(".map"))) throw new Error("Production source map detected");
const forbidden = [/VITE_.*SECRET/i, /BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY/, /local-only/];
for (const path of output.filter((candidate) => /\.(js|css|html|json)$/.test(candidate))) {
  const content = readFileSync(path, "utf8");
  if (forbidden.some((pattern) => pattern.test(content)))
    throw new Error(`Development secret marker detected in ${path}`);
}
