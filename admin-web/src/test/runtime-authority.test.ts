import {readdirSync, readFileSync, statSync} from "node:fs";
import {resolve} from "node:path";

function files(root: string): string[] {
  return readdirSync(root).flatMap((name) => {
    const path = resolve(root, name);
    return statSync(path).isDirectory() ? files(path) : [path];
  });
}

describe("authoritative administration runtime", () => {
  it("has no runtime dependency on deterministic studio data", () => {
    const runtimeFiles = files(resolve("src")).filter(
      (path) => !path.includes(resolve("src/test")) && !path.endsWith("data.ts"),
    );
    for (const path of runtimeFiles) {
      expect(readFileSync(path, "utf8"), path).not.toMatch(
        /from\s+["'][^"']*studio\/data|from\s+["']\.\.\/data["']/,
      );
    }
  });

  it("connects all 26 administration pages plus login and step-up screens", () => {
    const pageSource = files(resolve("src/features/studio/pages"))
      .map((path) => readFileSync(path, "utf8"))
      .join("\n");
    const authSource = readFileSync(resolve("src/features/studio/AuthPages.tsx"), "utf8");
    expect([...pageSource.matchAll(/export function \w+Page/g)]).toHaveLength(26);
    expect([...authSource.matchAll(/export function \w+Page/g)]).toHaveLength(2);
    expect(pageSource).toContain("useAdminRepository");
    expect(pageSource).not.toContain("previewState");
  });

  it("proxies the public backend status probe without opening the participant API boundary", () => {
    const viteConfig = readFileSync(resolve("vite.config.ts"), "utf8");
    expect(viteConfig).toContain('"/v1/status": {target: publicApiProxy');
    expect(viteConfig).not.toContain('"/v1/":');
  });
});
