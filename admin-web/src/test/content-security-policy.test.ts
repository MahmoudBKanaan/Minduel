import {readFileSync} from "node:fs";
import {resolve} from "node:path";

describe("content and dependency allow-lists", () => {
  const root = resolve(import.meta.dirname, "../..");
  const html = readFileSync(resolve(root, "index.html"), "utf8");
  const nginx = readFileSync(resolve(root, "container/nginx.conf"), "utf8");
  const policy = JSON.parse(
    readFileSync(resolve(root, "../config/security/content-dependency-allowlist.json"), "utf8"),
  ) as {
    runtimeRemoteContent: Record<string, string[]>;
    adminWeb: {requiredCsp: Record<string, string[]>};
  };

  it("loads no arbitrary remote runtime scripts, styles, fonts, frames, or media", () => {
    expect(
      Object.values(policy.runtimeRemoteContent).every((entries) => entries.length === 0),
    ).toBe(true);
    expect(html).not.toMatch(/<(script|link)[^>]+https?:\/\//i);
  });

  it("contains every required fail-closed CSP directive", () => {
    for (const [directive, sources] of Object.entries(policy.adminWeb.requiredCsp)) {
      expect(html).toContain(`${directive} ${sources.join(" ")}`);
      expect(nginx).toContain(`${directive} ${sources.join(" ")}`);
    }
    expect(nginx).toContain('add_header Content-Security-Policy "');
    expect(html).not.toContain("connect-src 'self' https:");
    expect(html).not.toContain("data:");
    expect(nginx).not.toContain("data:");
    expect(html).not.toContain("'unsafe-inline'");
    expect(html).not.toContain("'unsafe-eval'");
    expect(html).not.toMatch(/(?:^|;)\s*[a-z-]+-src\s+\*/);
  });

  it("uses only exact registry dependency versions", () => {
    const manifest = JSON.parse(readFileSync(resolve(root, "package.json"), "utf8")) as {
      dependencies: Record<string, string>;
      devDependencies: Record<string, string>;
    };
    for (const version of Object.values({...manifest.dependencies, ...manifest.devDependencies})) {
      expect(version).toMatch(/^\d+\.\d+\.\d+(?:-[0-9A-Za-z.-]+)?$/);
      expect(version).not.toMatch(/^(?:git\+|https?:|file:|workspace:)|[~*^xX]/);
    }
  });
});
