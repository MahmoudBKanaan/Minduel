import {readFileSync} from "node:fs";
import {dirname, join} from "node:path";
import {fileURLToPath} from "node:url";
import {describe, expect, it} from "vitest";

const stylesRoot = join(dirname(fileURLToPath(import.meta.url)), "..", "styles");

describe("Management SPA typography", () => {
  it("uses self-hosted Roboto for every English text role", () => {
    const tokens = readFileSync(join(stylesRoot, "tokens.css"), "utf8");

    expect(tokens).toContain('font-family: "Roboto"');
    expect(tokens).toContain('url("/fonts/roboto-regular.ttf")');
    expect(tokens).toContain('url("/fonts/roboto-medium.ttf")');
    expect(tokens).toContain('url("/fonts/roboto-bold.ttf")');
    expect(tokens).toContain('--font-sans: "Roboto", "Minduel Arabic"');
    expect(tokens).toContain('--font-mono: "Roboto", "Minduel Arabic"');
  });

  it("keeps Arabic glyphs on the dedicated Arabic family", () => {
    const tokens = readFileSync(join(stylesRoot, "tokens.css"), "utf8");

    expect(tokens).toContain('font-family: "Minduel Arabic"');
    expect(tokens).toContain('url("/fonts/ge-ss-two-medium.otf")');
    expect(tokens).toContain("unicode-range: U+0600-06FF");
  });
});
