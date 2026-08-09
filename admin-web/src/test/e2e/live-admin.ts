import {createHmac} from "node:crypto";
import {readFileSync} from "node:fs";
import {resolve} from "node:path";
import {expect, type APIRequestContext, type Page} from "@playwright/test";

const ISSUER = "https://auth.minduel.local/admin";
const TOKEN_KEY = "minduel-admin-session-token";

type JsonObject = Record<string, unknown>;

function localEnvironment(): Record<string, string> {
  const result: Record<string, string> = {};
  try {
    const source = readFileSync(resolve(import.meta.dirname, "../../../..", ".env.local"), "utf8");
    for (const rawLine of source.split(/\r?\n/)) {
      const line = rawLine.trim();
      if (line === "" || line.startsWith("#") || !line.includes("=")) continue;
      const separator = line.indexOf("=");
      result[line.slice(0, separator)] = line.slice(separator + 1);
    }
  } catch {
    // CI normally supplies the credential directly instead of a local environment file.
  }
  return result;
}

const fileEnvironment = localEnvironment();

export const liveAdminEnabled = process.env.PLAYWRIGHT_LIVE_ADMIN === "1";
export const adminApiUrl = (
  process.env.MINDUEL_ADMIN_API_URL ??
  `${process.env.PLAYWRIGHT_BASE_URL ?? "https://admin.minduel.local"}/admin/v1`
).replace(/\/$/, "");

function providerKey(): Buffer {
  const encoded = process.env.ADMIN_LOCAL_PROVIDER_KEY ?? fileEnvironment.ADMIN_LOCAL_PROVIDER_KEY;
  if (!encoded) throw new Error("ADMIN_LOCAL_PROVIDER_KEY is required for live admin acceptance");
  return Buffer.from(encoded, "base64");
}

function assertion(subject: string): string {
  return createHmac("sha256", providerKey())
    .update(`${ISSUER}\n${subject}`, "utf8")
    .digest("base64url");
}

export interface LiveAdminSession {
  readonly token: string;
  readonly context: JsonObject;
}

export async function login(
  request: APIRequestContext,
  subject: string,
  requireStepUp = false,
): Promise<LiveAdminSession> {
  const body = {issuer: ISSUER, subject, assertion: assertion(subject)};
  const response = await request.post(`${adminApiUrl}/auth/local`, {data: body});
  await expect(
    response,
    `local admin login failed for ${subject}: ${await response.text()}`,
  ).toBeOK();
  const issued = (await response.json()) as JsonObject;
  const token = typeof issued.token === "string" ? issued.token : "";
  if (!token) throw new Error(`local admin login did not issue a token for ${subject}`);
  if (!requireStepUp) return {token, context: issued};

  const elevated = await request.post(`${adminApiUrl}/auth/step-up`, {
    data: body,
    headers: {Authorization: `Bearer ${token}`},
  });
  await expect(
    elevated,
    `local admin step-up failed for ${subject}: ${await elevated.text()}`,
  ).toBeOK();
  return {token, context: (await elevated.json()) as JsonObject};
}

export function adminHeaders(
  token: string,
  purpose: string,
  correlationId?: string,
): Record<string, string> {
  return {
    Authorization: `Bearer ${token}`,
    "Content-Type": "application/json",
    "X-Admin-Purpose": purpose,
    ...(correlationId ? {"X-Correlation-Id": correlationId} : {}),
  };
}

export async function json(response: Awaited<ReturnType<APIRequestContext["get"]>>) {
  await expect(
    response,
    `admin request failed: ${String(response.status())} ${await response.text()}`,
  ).toBeOK();
  return (await response.json()) as JsonObject;
}

export function versionOf(resource: JsonObject): number {
  const value = resource.lockVersion ?? resource.version;
  if (typeof value !== "number") throw new Error("authoritative resource has no numeric version");
  return value;
}

export function requiredFixture(name: string): string {
  const value = process.env[name];
  if (!value) throw new Error(`${name} must identify a seeded local acceptance fixture`);
  return value;
}

export async function installSession(page: Page, token: string): Promise<void> {
  await page.addInitScript(
    ({key, value}) => {
      window.sessionStorage.setItem(key, value);
    },
    {key: TOKEN_KEY, value: token},
  );
}
