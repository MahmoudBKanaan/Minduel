import {expect, test} from "@playwright/test";

const accountId = "11111111-1111-4111-8111-111111111111";
const permissions = [
  "CONTENT_READ",
  "CONTENT_AUTHOR",
  "CONTENT_APPROVE",
  "CONTENT_PUBLISH",
  "MODERATION_READ",
  "MODERATION_INVESTIGATE",
  "MODERATION_SANCTION",
  "APPEAL_DECIDE",
  "PRIVACY_READ",
  "PRIVACY_WRITE",
  "SUPPORT_READ",
  "SUPPORT_WRITE",
  "CONFIGURATION_READ",
  "CONFIGURATION_WRITE",
  "OPERATIONS_READ",
  "AUDIT_READ",
  "ACCESS_REVIEW_WRITE",
  "RELEASE_EVIDENCE_READ",
  "RELEASE_EVIDENCE_WRITE",
];
const competition = {
  id: "c1",
  competitionId: "c",
  title: "Conversation and curiosity",
  description: "Explore different perspectives",
  language: "en",
  difficulty: "STANDARD",
  safetyClass: "GENERAL",
  lifecycle: "DRAFT",
  version: 2,
  lockVersion: 7,
  vector: JSON.stringify(Array.from({length: 32}, () => 0)),
  examples: '["Describe a surprising discovery"]',
  warnings: [],
  algorithmVersion: "v1",
};
const question = {
  id: "q1",
  questionId: "q",
  wording: "كيف تتعلم شيئاً جديداً؟",
  language: "ar",
  explanation: "ناقش طرق التعلم",
  tags: ["تعلم"],
  lifecycle: "IN_REVIEW",
  version: 1,
  lockVersion: 3,
  neutral: true,
};
const privacy = {
  id: "p1",
  type: "EXPORT",
  status: "PROCESSING",
  identityVerificationStatus: "VERIFIED",
  version: 4,
  processorSteps: [{id: "step1", processorKey: "Object storage", status: "PROCESSING", version: 2}],
  exceptions: [],
};
const flag = {
  id: "f1",
  key: "conversation.enabled",
  environment: "LOCAL",
  enabled: true,
  valueJson: '{"type":"INTEGER","value":8}',
  version: 4,
};
const audit = {
  id: "a1",
  action: "CONTENT_APPROVE",
  objectType: "QUESTION",
  outcome: "SUCCESS",
  occurredAt: "2026-09-10T08:30:00Z",
  purpose: "Independent review",
  metadata: {changes: {title: "Reviewed wording"}},
};
const fixtures: Record<string, unknown> = {
  "/operations/status": {
    health: {status: "HEALTHY", postgresHealthy: true},
    queues: {ephemeral: 12},
    media: {rooms: {openRooms: 3}},
    retention: {privacyRequests: {pending: 2}},
  },
  "/content/competitions": [competition],
  "/content/questions": [question],
  "/content/COMPETITION/c1": competition,
  "/content/QUESTION/q1": question,
  "/content/assessment-packs": [
    {id: "pack1", semanticVersion: "2.0", language: "en", lifecycle: "ACTIVE", expectedItems: 100},
  ],
  "/content/review": [question],
  "/moderation/reports": [
    {id: "r1", reasonCode: "HARASSMENT", severity: "HIGH", caseId: "case1", caseState: "OPEN"},
  ],
  "/moderation/cases/case1": {
    id: "case1",
    state: "IN_REVIEW",
    priority: "MEDIUM",
    version: 3,
    findings: [{summary: "Evidence needs review", determination: "INCONCLUSIVE"}],
  },
  "/moderation/appeals": [
    {id: "appeal1", statement: "Please review this decision", state: "OPEN", version: 1},
  ],
  "/privacy/requests": [privacy],
  "/privacy/requests/p1": privacy,
  "/privacy/requests/p2": {...privacy, id: "p2", type: "DELETION"},
  "/privacy/holds": [
    {
      id: "h1",
      authorityRef: "Authority reference",
      status: "ACTIVE",
      scope: ["request:p1"],
      version: 2,
    },
  ],
  [`/support/accounts/${accountId}`]: {
    id: accountId,
    status: "ACTIVE",
    displayName: "Support participant",
  },
  [`/support/accounts/${accountId}/sessions`]: [
    {id: "s1", deviceDisplayName: "Test Android phone", platform: "ANDROID", revokedAt: null},
  ],
  [`/support/accounts/${accountId}/technical`]: {
    accountId,
    deviceCount: 2,
    privacyRequests: [{status: "PROCESSING"}],
  },
  "/configuration/feature-flags": [flag],
  "/configuration/runtime": [{...flag, key: "queue.capacity", schemaVersion: 1}],
  "/configuration/kill-switches": [
    {key: "RANDOM_MATCHING", environment: "LOCAL", active: false, version: null},
  ],
  "/audit/events": [audit],
  "/audit/events/a1": audit,
  "/release-evidence": [
    {id: "e1", title: "Local acceptance results", status: "COLLECTED", evidenceVersion: 1},
  ],
  "/release-evidence/e1": {
    id: "e1",
    title: "Local acceptance results",
    status: "COLLECTED",
    summary: "Local checks completed",
    sourceRef: "docs/release/local-acceptance.md",
    releaseKey: "local-v1",
    evidenceType: "LOCAL_ACCEPTANCE",
  },
};
const routes = [
  ["/overview", "Operations overview", "Postgres healthy"],
  ["/operations/console", "Operations console", "Management workspaces"],
  ["/content/competitions", "Competitions", competition.title],
  ["/content/competitions/c1", "Competition editor", competition.description],
  ["/content/questions", "Questions", question.wording],
  ["/content/questions/q1", "Question editor", question.explanation],
  ["/content/assessment-pack", "Assessment packs", "100"],
  ["/content/review", "Content review queue", question.wording],
  ["/moderation/reports", "Moderation report queue", "Harassment"],
  ["/moderation/reports/case1", "Moderation case", "Evidence needs review"],
  ["/moderation/appeals", "Appeal queue", "Please review this decision"],
  ["/privacy/requests", "Privacy request queue", "Processing"],
  ["/privacy/exports/p1", "Export request", "Object storage"],
  ["/privacy/deletions/p2", "Deletion request", "Object storage"],
  ["/privacy/processors/p1", "Processor operation", "Object storage"],
  ["/privacy/legal-holds", "Legal holds", "Authority reference"],
  ["/support/accounts", "Support account lookup", "Support participant"],
  [`/support/sessions/${accountId}`, "Participant sessions", "Test Android phone"],
  [`/support/technical/${accountId}`, "Technical state", "Device count"],
  ["/configuration/feature-flags", "Feature flags", "conversation.enabled"],
  ["/configuration/kill-switches", "Kill switches", "Random matching"],
  ["/configuration/runtime", "Runtime configuration", "queue.capacity"],
  ["/audit", "Audit search", "Independent review"],
  ["/audit/a1", "Audit event", "Reviewed wording"],
  ["/release/gates", "Release gates", "Local acceptance results"],
  ["/release/evidence/e1", "Release evidence", "Local checks completed"],
] as const;

for (const locale of ["en", "ar"] as const) {
  test.describe(`Populated management pages (${locale})`, () => {
    test.beforeEach(async ({page}) => {
      await page.addInitScript((value) => {
        sessionStorage.setItem("minduel-admin-session-token", "browser-fixture");
        localStorage.setItem("minduel-admin-locale", value);
      }, locale);
      await page.route("**/admin/v1/**", async (route) => {
        const path = new URL(route.request().url()).pathname.replace("/admin/v1", "");
        const body =
          path === "/auth/me"
            ? {
                session: {
                  id: "staff1",
                  administratorId: "admin1",
                  displayName: "Management reviewer",
                  roles: ["SYSTEM_ADMINISTRATOR"],
                  stepUpSatisfied: true,
                  expiresAt: "2099-01-01T00:00:00Z",
                },
                permissions,
              }
            : fixtures[path];
        if (body === undefined) throw new Error(`Missing browser fixture for ${path}`);
        await route.fulfill({json: body});
      });
    });
    for (const [path, heading, data] of routes) {
      test(`${heading} presents its records`, async ({page}, testInfo) => {
        const errors: string[] = [];
        page.on("pageerror", (error) => errors.push(error.message));
        await page.goto(path);
        await expect(
          page.getByRole("heading", {name: heading, exact: true, level: 1}),
        ).toBeVisible();
        await expect(page.getByText(/^Access purpose:/)).toHaveCount(0);
        if (path === "/support/accounts") {
          await page.getByLabel("Participant account ID").fill(accountId);
          await page.getByRole("button", {name: "Find account"}).click();
        }
        // Numbers use Arabic numerals when the selected locale is Arabic.
        await expect(
          page.getByText(data === "100" ? /^(100|١٠٠)$/ : data, {exact: true}).first(),
        ).toBeAttached();
        await expect(page.locator("pre")).toHaveCount(0);
        await expect(page.getByText("Command payload (JSON)")).toHaveCount(0);
        await expect(page.getByText("Path parameters (JSON)")).toHaveCount(0);
        expect(errors).toEqual([]);
        await expect(page.locator("html")).toHaveAttribute("dir", locale === "ar" ? "rtl" : "ltr");
        if (
          [
            "/overview",
            "/content/competitions/c1",
            "/release/gates",
            "/configuration/feature-flags",
          ].includes(path)
        )
          await page.screenshot({path: testInfo.outputPath("populated-page.png"), fullPage: true});
      });
    }
  });
}
