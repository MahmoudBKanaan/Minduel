import {expect, test} from "@playwright/test";
import {
  adminApiUrl,
  adminHeaders,
  installSession,
  json,
  liveAdminEnabled,
  login,
  requiredFixture,
  versionOf,
} from "./live-admin";

type JsonObject = Record<string, unknown>;

test.describe("Phase 10 authoritative local administration", () => {
  test.describe.configure({mode: "serial"});
  test.skip(!liveAdminEnabled, "set PLAYWRIGHT_LIVE_ADMIN=1 to mutate the isolated local stack");

  let approvedContentId = "";
  let featureFlagKey = "";
  let featureFlagId = "";

  test("approves independently authored content through the SPA", async ({page, request}) => {
    const author = await login(request, "local-content-editor");
    const stableKey = `phase10-${String(Date.now())}`;
    const vector = Array.from({length: 32}, (_, index) => (index === 0 ? 1 : 0));
    const created = await json(
      await request.post(`${adminApiUrl}/content/competitions/drafts`, {
        headers: adminHeaders(author.token, "Phase 10 content authoring"),
        data: {
          stableKey,
          language: "en",
          difficulty: "STANDARD",
          durationMinutes: 10,
          safetyClass: "GENERAL",
          localization: {
            title: "Phase 10 local acceptance",
            description: "Synthetic local-only Playwright content",
            examples: [],
            warnings: [],
          },
          vector,
          algorithmVersion: "local-v1",
        },
      }),
    );
    approvedContentId = String(created.id);
    await json(
      await request.post(`${adminApiUrl}/content/COMPETITION/${approvedContentId}/review`, {
        headers: adminHeaders(author.token, "Phase 10 content submission"),
        data: {expectedVersion: versionOf(created), changeReason: "Live acceptance review"},
      }),
    );

    const reviewer = await login(request, "local-content-reviewer", true);
    await installSession(page, reviewer.token);
    await page.goto("/content/review");
    await expect(page.getByRole("heading", {name: "Content review queue"})).toBeVisible();
    await page
      .getByRole("row")
      .filter({has: page.locator(`a[href="/content/competitions/${approvedContentId}"]`)})
      .getByRole("button", {name: "View Phase 10 local acceptance"})
      .click();
    await page.getByRole("button", {name: "Approve content version"}).click();
    await page.getByLabel("Change reason").fill("Independent approval");
    await page
      .locator("form")
      .filter({has: page.getByLabel("Change reason")})
      .getByRole("button", {name: "Approve content version"})
      .click();
    await expect(page.getByText("Changes saved", {exact: true})).toBeVisible();

    const approved = await json(
      await request.get(`${adminApiUrl}/content/COMPETITION/${approvedContentId}`, {
        headers: adminHeaders(reviewer.token, "Verify independent content approval"),
      }),
    );
    expect(approved.lifecycle).toBe("APPROVED");
  });

  test("records a moderation action and decides an appeal", async ({request}) => {
    const caseId = requiredFixture("MINDUEL_E2E_MODERATION_CASE_ID");
    const appealId = requiredFixture("MINDUEL_E2E_APPEAL_ID");
    const lead = await login(request, "local-trust-safety-lead", true);
    const moderationCase = await json(
      await request.get(`${adminApiUrl}/moderation/cases/${caseId}`, {
        headers: adminHeaders(lead.token, "Phase 10 moderation acceptance"),
      }),
    );
    const action = await json(
      await request.post(`${adminApiUrl}/moderation/cases/${caseId}/actions`, {
        headers: adminHeaders(lead.token, "Phase 10 moderation action"),
        data: {
          expectedVersion: versionOf(moderationCase),
          actionType: "WARNING",
          reasonCode: "LOCAL_ACCEPTANCE",
          startsAt: null,
          endsAt: null,
          changeReason: "Synthetic local Phase 10 acceptance",
        },
      }),
    );
    expect(action.id).toBeTruthy();

    const appealsResponse = await request.get(`${adminApiUrl}/moderation/appeals`, {
      headers: adminHeaders(lead.token, "Phase 10 appeal lookup"),
    });
    await expect(appealsResponse).toBeOK();
    const appeals = (await appealsResponse.json()) as JsonObject[];
    const appeal = appeals.find((item) => item.id === appealId);
    if (!appeal) throw new Error(`seeded appeal ${appealId} was not returned by the admin API`);
    const decision = await json(
      await request.post(`${adminApiUrl}/moderation/appeals/${appealId}/decision`, {
        headers: adminHeaders(lead.token, "Phase 10 appeal decision"),
        data: {
          expectedVersion: versionOf(appeal),
          decision: "UPHOLD",
          changeReason: "Synthetic local Phase 10 acceptance",
        },
      }),
    );
    expect(decision.status ?? decision.decision).toBeTruthy();
  });

  test("processes a verified privacy request", async ({request}) => {
    const requestId = requiredFixture("MINDUEL_E2E_PRIVACY_REQUEST_ID");
    const operator = await login(request, "local-privacy-operator", true);
    const privacyRequest = await json(
      await request.get(`${adminApiUrl}/privacy/requests/${requestId}`, {
        headers: adminHeaders(operator.token, "Phase 10 privacy acceptance"),
      }),
    );
    const verified = await json(
      await request.patch(`${adminApiUrl}/privacy/requests/${requestId}/verification`, {
        headers: adminHeaders(operator.token, "Phase 10 privacy verification"),
        data: {
          expectedVersion: versionOf(privacyRequest),
          status: "VERIFIED",
          method: "LOCAL_TEST",
          changeReason: "Synthetic local Phase 10 acceptance",
        },
      }),
    );
    const processing = await json(
      await request.post(`${adminApiUrl}/privacy/requests/${requestId}/processing`, {
        headers: adminHeaders(operator.token, "Phase 10 privacy processing"),
        data: {
          expectedVersion: versionOf(verified),
          changeReason: "Start local acceptance processing",
        },
      }),
    );
    expect(processing.status).toBe("PROCESSING");
  });

  test("updates a typed feature flag through the SPA", async ({page, request}) => {
    const administrator = await login(request, "local-system-administrator", true);
    featureFlagKey = `phase10.acceptance.${String(Date.now())}`;
    await installSession(page, administrator.token);
    await page.goto("/configuration/feature-flags");
    await expect(page.getByRole("heading", {name: "Feature flags"})).toBeVisible();
    await page.getByRole("button", {name: "Create feature flag"}).click();
    await page.getByLabel("Config key").fill(featureFlagKey);
    await page.getByRole("combobox", {name: "Enabled", exact: true}).selectOption("true");
    await page.getByRole("combobox", {name: "Value", exact: true}).selectOption("true");
    await page.getByLabel("Change reason").fill("Synthetic local Phase 10 acceptance");
    await page
      .locator("form")
      .filter({has: page.getByLabel("Config key")})
      .getByRole("button", {name: "Create feature flag"})
      .click();
    await expect(page.getByText("Changes saved", {exact: true})).toBeVisible();

    const response = await request.get(
      `${adminApiUrl}/configuration/feature-flags?environment=LOCAL`,
      {
        headers: adminHeaders(administrator.token, "Verify Phase 10 feature flag"),
      },
    );
    await expect(response).toBeOK();
    const flags = (await response.json()) as JsonObject[];
    expect(flags).toContainEqual(expect.objectContaining({key: featureFlagKey, enabled: true}));
    featureFlagId = String(flags.find((flag) => flag.key === featureFlagKey)?.id);
  });

  test("reads immutable audit evidence for the accepted operations", async ({request}) => {
    const auditor = await login(request, "local-security-auditor");
    const now = Date.now();
    const response = await request.get(`${adminApiUrl}/audit/events`, {
      headers: adminHeaders(auditor.token, "Phase 10 immutable audit verification"),
      params: {
        from: new Date(now - 30 * 60_000).toISOString(),
        to: new Date(now + 60_000).toISOString(),
        limit: "200",
      },
    });
    await expect(response).toBeOK();
    const events = (await response.json()) as JsonObject[];
    expect(events).toEqual(
      expect.arrayContaining([
        expect.objectContaining({action: "CONTENT_APPROVE", objectId: approvedContentId}),
        expect.objectContaining({action: "FEATURE_FLAG_PUT"}),
      ]),
    );
    const flagEvent = events.find(
      (event) => event.action === "FEATURE_FLAG_PUT" && event.objectId === featureFlagId,
    );
    if (!flagEvent) throw new Error("feature-flag audit event was not persisted");
    const mutation = await request.put(`${adminApiUrl}/audit/events/${String(flagEvent.id)}`, {
      headers: adminHeaders(auditor.token, "Attempt immutable audit mutation"),
      data: {action: "TAMPER"},
    });
    expect([403, 405]).toContain(mutation.status());
    const persisted = await json(
      await request.get(`${adminApiUrl}/audit/events/${String(flagEvent.id)}`, {
        headers: adminHeaders(auditor.token, "Verify immutable audit event"),
      }),
    );
    expect(persisted).toMatchObject({id: flagEvent.id, action: flagEvent.action});
  });

  test("denies audit access to a content editor", async ({request}) => {
    const editor = await login(request, "local-content-editor");
    const response = await request.get(`${adminApiUrl}/audit/events`, {
      headers: adminHeaders(editor.token, "Verify server-side role denial"),
      params: {
        from: new Date(Date.now() - 60_000).toISOString(),
        to: new Date(Date.now() + 60_000).toISOString(),
      },
    });
    expect(response.status()).toBe(403);
  });
});
