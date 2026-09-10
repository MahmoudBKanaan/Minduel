import {randomBytes} from "node:crypto";
import {expect, test, type APIRequestContext} from "@playwright/test";
import {adminApiUrl, adminHeaders, liveAdminEnabled, login} from "./live-admin";

interface RoleCase {
  readonly subject: string;
  readonly role: string;
  readonly allowedPath: (fixture: string) => string;
  readonly deniedPath: (fixture: string) => string;
}

const auditQuery = () => {
  const now = Date.now();
  return (
    `?from=${encodeURIComponent(new Date(now - 60_000).toISOString())}` +
    `&to=${encodeURIComponent(new Date(now + 60_000).toISOString())}&limit=100`
  );
};

const uuidV7 = (): string => {
  const bytes = randomBytes(16);
  const timestamp = BigInt(Date.now());
  for (let index = 5; index >= 0; index -= 1) {
    bytes[index] = Number((timestamp >> BigInt((5 - index) * 8)) & 0xffn);
  }
  bytes[6] = ((bytes.at(6) ?? 0) & 0x0f) | 0x70;
  bytes[8] = ((bytes.at(8) ?? 0) & 0x3f) | 0x80;
  const hex = bytes.toString("hex");
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
};

const cases: readonly RoleCase[] = [
  {
    subject: "local-content-editor",
    role: "CONTENT_EDITOR",
    allowedPath: () => "/content/competitions",
    deniedPath: () => `/audit/events${auditQuery()}`,
  },
  {
    subject: "local-content-reviewer",
    role: "CONTENT_REVIEWER",
    allowedPath: () => "/content/competitions",
    deniedPath: () => "/privacy/requests",
  },
  {
    subject: "local-moderator",
    role: "MODERATOR",
    allowedPath: () => "/moderation/reports",
    deniedPath: () => "/content/competitions",
  },
  {
    subject: "local-trust-safety-lead",
    role: "TRUST_SAFETY_LEAD",
    allowedPath: () => "/moderation/reports",
    deniedPath: () => "/privacy/requests",
  },
  {
    subject: "local-privacy-operator",
    role: "PRIVACY_OPERATOR",
    allowedPath: () => "/privacy/requests",
    deniedPath: () => "/moderation/reports",
  },
  {
    subject: "local-support-agent",
    role: "SUPPORT_AGENT",
    allowedPath: (fixture) => `/support/accounts/${fixture}`,
    deniedPath: () => "/configuration/runtime",
  },
  {
    subject: "local-system-administrator",
    role: "SYSTEM_ADMINISTRATOR",
    allowedPath: () => "/operations/status",
    deniedPath: () => "/content/competitions",
  },
  {
    subject: "local-security-auditor",
    role: "SECURITY_AUDITOR",
    allowedPath: () => `/audit/events${auditQuery()}`,
    deniedPath: (fixture) => `/support/accounts/${fixture}`,
  },
];

const evidence: {role: string; subject: string; correlationId: string}[] = [];

async function assertStepUp(request: APIRequestContext, subject: string): Promise<string> {
  const session = await login(request, subject, true);
  const me = await request.get(`${adminApiUrl}/auth/me`, {
    headers: {Authorization: `Bearer ${session.token}`},
  });
  await expect(me, `${subject} step-up session is not authoritative`).toBeOK();
  const context = (await me.json()) as Record<string, unknown>;
  const sessionProjection = context.session as Record<string, unknown> | undefined;
  expect(sessionProjection?.stepUpSatisfied).toBe(true);
  return session.token;
}

test.describe("complete live administrator RBAC matrix", () => {
  test.describe.configure({mode: "serial"});
  test.skip(
    !liveAdminEnabled,
    "set PLAYWRIGHT_LIVE_ADMIN=1 for authoritative local RBAC acceptance",
  );

  for (const roleCase of cases) {
    test(`${roleCase.role}: allowed, denied, stepped-up and audited`, async ({request}) => {
      const supportAccount =
        process.env.MINDUEL_E2E_SUPPORT_ACCOUNT_ID ?? "00000000-0000-4000-8000-000000000101";
      const token = await assertStepUp(request, roleCase.subject);
      const correlationId = uuidV7();
      const allowed = await request.get(`${adminApiUrl}${roleCase.allowedPath(supportAccount)}`, {
        headers: adminHeaders(token, `RBAC matrix allowed ${roleCase.role}`, correlationId),
      });
      await expect(
        allowed,
        `${roleCase.role} allowed operation failed: ${await allowed.text()}`,
      ).toBeOK();

      const denied = await request.get(`${adminApiUrl}${roleCase.deniedPath(supportAccount)}`, {
        headers: adminHeaders(token, `RBAC matrix denied ${roleCase.role}`, uuidV7()),
      });
      expect(denied.status(), `${roleCase.role} crossed its server-side role boundary`).toBe(403);
      const effectiveCorrelationId = allowed.headers()["x-correlation-id"];
      expect(effectiveCorrelationId).toMatch(/^[0-9a-f-]{36}$/);
      if (!effectiveCorrelationId) throw new Error("Missing server correlation ID");
      evidence.push({
        role: roleCase.role,
        subject: roleCase.subject,
        correlationId: effectiveCorrelationId,
      });
    });
  }

  test("each role's privileged allowed operation has an immutable audit record", async ({
    request,
  }) => {
    expect(evidence).toHaveLength(cases.length);
    const auditor = await login(request, "local-security-auditor", true);
    for (const item of evidence) {
      const response = await request.get(`${adminApiUrl}/audit/events`, {
        headers: adminHeaders(auditor.token, `Verify ${item.role} RBAC audit evidence`),
        params: {
          from: new Date(Date.now() - 10 * 60_000).toISOString(),
          to: new Date(Date.now() + 60_000).toISOString(),
          correlationId: item.correlationId,
          limit: "20",
        },
      });
      await expect(response).toBeOK();
      const events = (await response.json()) as Record<string, unknown>[];
      expect(events, `no privileged audit event for ${item.role}`).toEqual(
        expect.arrayContaining([
          expect.objectContaining({correlationId: item.correlationId, outcome: "SUCCESS"}),
        ]),
      );
    }
  });
});
