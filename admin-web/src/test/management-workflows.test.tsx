import {QueryClient, QueryClientProvider} from "@tanstack/react-query";
import {render, screen, waitFor, within} from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {http, HttpResponse} from "msw";
import {setupServer} from "msw/node";
import {MemoryRouter, Routes, Route} from "react-router";
import type {ReactNode} from "react";
import {StudioProvider} from "../features/studio/StudioContext";
import {
  ConsentPoliciesPage,
  FeatureFlagsPage,
  KillSwitchesPage,
} from "../features/studio/pages/SupportConfigurationPages";
import {
  CompetitionListPage,
  ContentReviewPage,
  QuestionEditorPage,
} from "../features/studio/pages/ContentPages";
import {ExportRequestPage, ReportQueuePage} from "../features/studio/pages/ModerationPrivacyPages";
import {OperationsPage} from "../features/studio/pages/OperationsPage";
import {OperationsConsolePage} from "../features/studio/pages/OperationsConsolePage";

const server = setupServer();
let permissions = [
  "CONTENT_READ",
  "CONTENT_APPROVE",
  "CONFIGURATION_READ",
  "CONFIGURATION_WRITE",
  "MODERATION_READ",
  "MODERATION_INVESTIGATE",
  "PRIVACY_READ",
  "PRIVACY_WRITE",
];
beforeAll(() => {
  server.listen({onUnhandledRequest: "error"});
});
beforeEach(() => {
  permissions = [
    "CONTENT_READ",
    "CONTENT_APPROVE",
    "CONFIGURATION_READ",
    "CONFIGURATION_WRITE",
    "MODERATION_READ",
    "MODERATION_INVESTIGATE",
    "PRIVACY_READ",
    "PRIVACY_WRITE",
  ];
  window.sessionStorage.setItem("minduel-admin-session-token", "synthetic-session");
  server.use(
    http.get("*/admin/v1/auth/me", () =>
      HttpResponse.json({
        session: {id: "staff-session", roles: ["SYSTEM_ADMINISTRATOR"], stepUpSatisfied: true},
        permissions,
      }),
    ),
  );
});
afterEach(() => {
  server.resetHandlers();
  window.sessionStorage.clear();
});
afterAll(() => {
  server.close();
});
function show(element: ReactNode, path = "/", pattern = path) {
  return render(
    <QueryClientProvider client={new QueryClient({defaultOptions: {queries: {retry: false}}})}>
      <StudioProvider>
        <MemoryRouter initialEntries={[path]}>
          <Routes>
            <Route path={pattern} element={element} />
          </Routes>
        </MemoryRouter>
      </StudioProvider>
    </QueryClientProvider>,
  );
}
async function save(label: string, field = "Change reason") {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText(field), "Reviewed during acceptance");
  const form = screen.getByLabelText(field).closest("form");
  if (!form) throw new Error("Missing editor");
  await user.click(within(form).getByRole("button", {name: label}));
}
it("places competition creation in the page header without an available-actions card", async () => {
  permissions.push("CONTENT_AUTHOR");
  server.use(http.get("*/admin/v1/content/competitions", () => HttpResponse.json([])));

  const {container} = show(<CompetitionListPage />);
  const create = await screen.findByRole("button", {name: "Create competition draft"});

  expect(create.closest(".page-header__actions")).not.toBeNull();
  expect(container).not.toHaveTextContent("Available actions");
});
it("renders nested operational data as readable labels and statuses", async () => {
  server.use(
    http.get("*/admin/v1/operations/status", () =>
      HttpResponse.json({
        health: {status: "HEALTHY", postgresHealthy: true},
        queues: {ephemeral: 12},
        media: {rooms: {openRooms: 3}},
        retention: {privacyRequests: {pending: 2}},
        releaseEvidence: {byStatus: {collected: 4}},
      }),
    ),
  );
  const {container} = show(<OperationsPage />);
  const user = userEvent.setup();
  await screen.findByRole("button", {name: "Expand Health"});
  for (const section of ["Health", "Queues", "Media", "Retention", "Release evidence"]) {
    expect(screen.getByRole("button", {name: `Expand ${section}`})).toHaveAttribute(
      "aria-expanded",
      "false",
    );
  }
  expect(screen.getByText("Healthy")).not.toBeVisible();
  expect(screen.getByText("Open rooms")).not.toBeVisible();
  expect(screen.getByText("12")).not.toBeVisible();
  await user.click(screen.getByRole("button", {name: "Expand Health"}));
  expect(screen.getByText("Healthy")).toBeVisible();
  await user.click(screen.getByRole("button", {name: "Expand Media"}));
  expect(screen.getByRole("button", {name: "Collapse Media"})).toHaveAttribute(
    "aria-expanded",
    "true",
  );
  expect(screen.getByText("Open rooms")).toBeVisible();
  expect(container.querySelector(".resource-details--operations")).not.toBeNull();
  expect(container.querySelector("pre")).toBeNull();
});
it("renders management workspace destinations as Material navigation tiles", async () => {
  const {container} = show(<OperationsConsolePage />);
  await waitFor(() => {
    expect(container.querySelectorAll(".workspace-link").length).toBeGreaterThan(0);
  });
  for (const link of container.querySelectorAll(".workspace-link")) {
    expect(link).toHaveClass("workspace-link");
    expect(link.querySelector(".icon")).not.toBeNull();
  }
});
it("selects the actual question and lock version for review", async () => {
  let body: unknown;
  server.use(
    http.get("*/admin/v1/content/review", () =>
      HttpResponse.json([
        {
          id: "question-7",
          questionId: "question",
          wording: "How do cities adapt?",
          lifecycle: "IN_REVIEW",
          lockVersion: 9,
          version: 2,
        },
      ]),
    ),
    http.post("*/admin/v1/content/QUESTION/question-7/approve", async ({request}) => {
      body = await request.json();
      return HttpResponse.json({id: "question-7", lockVersion: 10});
    }),
  );
  show(<ContentReviewPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "View How do cities adapt?"}));
  await user.click(await screen.findByRole("button", {name: "Approve content version"}));
  await save("Approve content version");
  await waitFor(() => {
    expect(body).toEqual({expectedVersion: 9, changeReason: "Reviewed during acceptance"});
  });
});
it("edits a typed flag without losing its value envelope", async () => {
  let body: unknown;
  server.use(
    http.get("*/admin/v1/configuration/feature-flags", () =>
      HttpResponse.json([
        {
          id: "flag-1",
          key: "queue.enabled",
          enabled: false,
          valueJson: {type: "INTEGER", value: 8},
          version: 6,
          environment: "LOCAL",
        },
      ]),
    ),
    http.put("*/admin/v1/configuration/feature-flags/queue.enabled", async ({request}) => {
      body = await request.json();
      return HttpResponse.json({id: "flag-1", version: 7});
    }),
  );
  show(<FeatureFlagsPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "View queue.enabled"}));
  await user.click(await screen.findByRole("button", {name: "Update feature flag"}));
  expect(screen.getByLabelText("Value")).toHaveValue(8);
  await user.selectOptions(screen.getByLabelText("Enabled"), "true");
  await save("Update feature flag");
  await waitFor(() => {
    expect(body).toEqual({
      environment: "LOCAL",
      expectedVersion: 6,
      enabled: true,
      value: {type: "INTEGER", value: 8},
      changeReason: "Reviewed during acceptance",
    });
  });
});
it("uses null version for a switch that has never been persisted", async () => {
  let body: unknown;
  server.use(
    http.get("*/admin/v1/configuration/kill-switches", () =>
      HttpResponse.json([
        {key: "RANDOM_MATCHING", active: false, version: null, environment: "LOCAL"},
      ]),
    ),
    http.put("*/admin/v1/configuration/kill-switches/RANDOM_MATCHING", async ({request}) => {
      body = await request.json();
      return HttpResponse.json({version: 0});
    }),
  );
  show(<KillSwitchesPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "View RANDOM_MATCHING"}));
  await user.click(await screen.findByRole("button", {name: "Update kill switch"}));
  await user.selectOptions(screen.getByLabelText("Active"), "true");
  await save("Update kill switch");
  await waitFor(() => {
    expect(body).toMatchObject({expectedVersion: null, active: true});
  });
});
it("publishes a new immutable bilingual consent-policy version", async () => {
  let body: unknown;
  server.use(
    http.get("*/admin/v1/configuration/consent-policies", () =>
      HttpResponse.json([
        {
          id: "policy-terms",
          policyType: "TERMS",
          version: "local-2.0.0",
          mandatory: true,
          englishTitle: "Terms of Service",
          englishBody: "Complete English terms",
          arabicTitle: "شروط الخدمة",
          arabicBody: "نص الشروط الكامل",
        },
      ]),
    ),
    http.put("*/admin/v1/configuration/consent-policies/TERMS", async ({request}) => {
      body = await request.json();
      return HttpResponse.json({id: "policy-terms-v3", version: "local-3.0.0"});
    }),
  );
  show(<ConsentPoliciesPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "View Terms of Service"}));
  await user.click(await screen.findByRole("button", {name: "Publish updated policy"}));
  await user.clear(screen.getByLabelText("Version"));
  await user.type(screen.getByLabelText("Version"), "local-3.0.0");
  await save("Publish updated policy");
  await waitFor(() => {
    expect(body).toEqual({
      expectedPolicyVersion: "local-2.0.0",
      version: "local-3.0.0",
      englishTitle: "Terms of Service",
      englishBody: "Complete English terms",
      arabicTitle: "شروط الخدمة",
      arabicBody: "نص الشروط الكامل",
      changeReason: "Reviewed during acceptance",
    });
  });
});
it("uses the processor step version rather than the parent request version", async () => {
  let body: unknown;
  server.use(
    http.get("*/admin/v1/privacy/requests/request-1", () =>
      HttpResponse.json({
        id: "request-1",
        version: 12,
        type: "EXPORT",
        status: "IN_PROGRESS",
        processorSteps: [{id: "step-1", processorKey: "mail", status: "PROCESSING", version: 3}],
        exceptions: [],
      }),
    ),
    http.patch(
      "*/admin/v1/privacy/requests/request-1/processor-steps/step-1",
      async ({request}) => {
        body = await request.json();
        return HttpResponse.json({id: "step-1", version: 4});
      },
    ),
  );
  show(<ExportRequestPage />, "/privacy/exports/request-1", "/privacy/exports/:id");
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "Update processor step"}));
  await user.selectOptions(screen.getByLabelText("Processor steps"), "step-1");
  await save("Update processor step");
  await waitFor(() => {
    expect(body).toMatchObject({expectedVersion: 3, status: "COMPLETED"});
  });
});
it("does not expose write actions to a read-only staff member", async () => {
  permissions = ["CONFIGURATION_READ"];
  server.use(
    http.get("*/admin/v1/configuration/feature-flags", () =>
      HttpResponse.json([{id: "flag", key: "queue.enabled", version: 1}]),
    ),
  );
  show(<FeatureFlagsPage />);
  await userEvent.setup().click(await screen.findByRole("button", {name: "View queue.enabled"}));
  expect(screen.queryByRole("button", {name: "Update feature flag"})).toBeNull();
});
it("keeps the edit visible when the server rejects a stale version", async () => {
  server.use(
    http.get("*/admin/v1/configuration/feature-flags", () =>
      HttpResponse.json([
        {
          id: "flag",
          key: "queue.enabled",
          version: 1,
          enabled: false,
          valueJson: {type: "BOOLEAN", value: false},
        },
      ]),
    ),
    http.put("*/admin/v1/configuration/feature-flags/queue.enabled", () =>
      HttpResponse.json(
        {
          title: "Changed by another administrator",
          status: 409,
          code: "ADMIN_STALE_VERSION",
          correlationId: "stale-1",
        },
        {status: 409},
      ),
    ),
  );
  show(<FeatureFlagsPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "View queue.enabled"}));
  await user.click(await screen.findByRole("button", {name: "Update feature flag"}));
  await save("Update feature flag");
  await screen.findByText("A newer version is available");
  expect(screen.getByLabelText("Change reason")).toHaveValue("Reviewed during acceptance");
});
it("offers valid moderation priorities and no editable routing payload", async () => {
  server.use(
    http.get("*/admin/v1/moderation/reports", () =>
      HttpResponse.json([
        {id: "report-1", reasonCode: "HARASSMENT", severity: "HIGH", caseId: null},
      ]),
    ),
  );
  const {container} = show(<ReportQueuePage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "View HARASSMENT"}));
  await user.click(await screen.findByRole("button", {name: "Open moderation case"}));
  expect(screen.getByLabelText("Priority")).toHaveValue("MEDIUM");
  expect(container.textContent).not.toContain("Path parameters");
  expect(container.textContent).not.toContain("Command payload");
});

it("creates configuration without inheriting the selected record version", async () => {
  let body: unknown;
  server.use(
    http.get("*/admin/v1/configuration/feature-flags", () =>
      HttpResponse.json([{id: "old", key: "existing", version: 10}]),
    ),
    http.put("*/admin/v1/configuration/feature-flags/new.flag", async ({request}) => {
      body = await request.json();
      return HttpResponse.json({id: "new", version: 0});
    }),
  );
  show(<FeatureFlagsPage />);
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "View existing"}));
  await user.click(await screen.findByRole("button", {name: "Create feature flag"}));
  await user.type(screen.getByLabelText("Config key"), "new.flag");
  await save("Create feature flag");
  await waitFor(() => {
    expect(body).toMatchObject({
      expectedVersion: null,
      enabled: false,
      value: {type: "BOOLEAN", value: false},
    });
  });
  expect(body).not.toHaveProperty("configKey");
});
it("preserves a neutral question and submits no vector", async () => {
  permissions.push("CONTENT_AUTHOR");
  let body: unknown;
  server.use(
    http.get("*/admin/v1/content/QUESTION/q1", () =>
      HttpResponse.json({
        id: "q1",
        lifecycle: "DRAFT",
        neutral: true,
        affinityTarget: null,
        lockVersion: 4,
        algorithmVersion: "v1",
      }),
    ),
    http.put("*/admin/v1/content/questions/q1/target", async ({request}) => {
      body = await request.json();
      return HttpResponse.json({id: "q1", lockVersion: 5});
    }),
  );
  show(<QuestionEditorPage />, "/content/questions/q1", "/content/questions/:id");
  const user = userEvent.setup();
  await user.click(await screen.findByRole("button", {name: "Update affinity preferences"}));
  expect(screen.getByLabelText("Neutral")).toHaveValue("true");
  expect(screen.queryByLabelText("Conscientiousness")).toBeNull();
  await save("Update affinity preferences");
  await waitFor(() => {
    expect(body).toMatchObject({neutral: true, values: null, expectedVersion: 4});
  });
});
