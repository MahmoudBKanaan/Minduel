import {QueryClient, QueryClientProvider} from "@tanstack/react-query";
import {render, screen, waitFor, within} from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {http, HttpResponse} from "msw";
import {setupServer} from "msw/node";
import {MemoryRouter, Route, Routes} from "react-router";
import {AdminApiClient} from "../api/admin-generated";
import {AdminRepository} from "../features/studio/adminRepository";
import {CompetitionEditorPage} from "../features/studio/pages/ContentPages";
import {StudioProvider} from "../features/studio/StudioContext";

const server = setupServer();

beforeAll(() => {
  server.listen({onUnhandledRequest: "error"});
});
afterEach(() => {
  server.resetHandlers();
  window.sessionStorage.clear();
  window.localStorage.clear();
});
afterAll(() => {
  server.close();
});

const sessionContext = {
  session: {
    id: "session-1",
    administratorId: "admin-1",
    displayName: "Local content editor",
    roles: ["CONTENT_EDITOR"],
    createdAt: "2026-08-09T08:00:00Z",
    lastSeenAt: "2026-08-09T08:00:00Z",
    inactivityExpiresAt: "2026-08-09T08:30:00Z",
    expiresAt: "2026-08-09T16:00:00Z",
    stepUpSatisfied: false,
    stepUpExpiresAt: null,
    revokedAt: null,
  },
  permissions: ["CONTENT_READ", "CONTENT_AUTHOR"],
};

describe("real admin repository contract behavior", () => {
  it("sends the bearer token, declared purpose and LOCAL query through the real client", async () => {
    server.use(
      http.get("*/admin/v1/configuration/feature-flags", ({request}) => {
        const url = new URL(request.url);
        expect(request.headers.get("authorization")).toBe("Bearer opaque-token");
        expect(request.headers.get("x-admin-purpose")).toBe("Contract verification");
        expect(url.searchParams.get("environment")).toBe("LOCAL");
        return HttpResponse.json([{id: "phase10.enabled", enabled: true, lockVersion: 3}]);
      }),
    );
    const repository = new AdminRepository(
      new AdminApiClient({baseUrl: "/admin/v1", getAccessToken: () => "opaque-token"}),
    );

    await expect(repository.featureFlags("Contract verification")).resolves.toEqual([
      {id: "phase10.enabled", enabled: true, lockVersion: 3},
    ]);
  });

  it("maps an MSW problem response to the typed stale-version error", async () => {
    server.use(
      http.put("*/admin/v1/configuration/feature-flags/phase10.enabled", async ({request}) => {
        expect(await request.json()).toEqual({
          environment: "LOCAL",
          expectedVersion: 1,
          enabled: false,
          value: {},
          changeReason: "Contract test",
        });
        return HttpResponse.json(
          {
            type: "about:blank",
            title: "The resource was changed by another administrator",
            status: 409,
            code: "ADMIN_STALE_VERSION",
            correlationId: "correlation-1",
          },
          {status: 409},
        );
      }),
    );
    const repository = new AdminRepository(
      new AdminApiClient({baseUrl: "/admin/v1", getAccessToken: () => "opaque-token"}),
    );

    const result = repository.command("putFeatureFlag", {
      path: {configKey: "phase10.enabled"},
      purpose: "Contract verification",
      body: {
        environment: "LOCAL",
        expectedVersion: 1,
        enabled: false,
        value: {},
        changeReason: "Contract test",
      },
    });
    await expect(result).rejects.toMatchObject({
      problem: {status: 409, code: "ADMIN_STALE_VERSION"},
    });
  });

  it("uses the queried server lock version in a component mutation", async () => {
    let submittedBody: unknown;
    server.use(
      http.get("*/admin/v1/auth/me", ({request}) => {
        expect(request.headers.get("authorization")).toBe("Bearer component-token");
        return HttpResponse.json(sessionContext);
      }),
      http.get("*/admin/v1/content/COMPETITION/competition-1", () =>
        HttpResponse.json({
          id: "competition-1",
          stableKey: "phase10",
          lockVersion: 7,
          lifecycle: "DRAFT",
          title: "Existing title",
          description: "Existing description",
          examples: ["Preserved example"],
          warnings: [],
        }),
      ),
      http.put("*/admin/v1/content/competitions/competition-1/localization", async ({request}) => {
        submittedBody = await request.json();
        expect(request.headers.get("authorization")).toBe("Bearer component-token");
        expect(request.headers.get("x-admin-purpose")).toBe("Competition version editing");
        return HttpResponse.json({id: "competition-1", lockVersion: 8});
      }),
    );
    window.sessionStorage.setItem("minduel-admin-session-token", "component-token");
    const queryClient = new QueryClient({defaultOptions: {queries: {retry: false}}});
    const user = userEvent.setup();
    render(
      <QueryClientProvider client={queryClient}>
        <StudioProvider>
          <MemoryRouter initialEntries={["/content/competitions/competition-1"]}>
            <Routes>
              <Route path="/content/competitions/:id" element={<CompetitionEditorPage />} />
            </Routes>
          </MemoryRouter>
        </StudioProvider>
      </QueryClientProvider>,
    );

    await screen.findByText("competition-1");
    await user.click(screen.getByRole("button", {name: "Update competition localisation"}));
    expect(screen.getByLabelText("Title")).toHaveValue("Existing title");
    expect(screen.getByLabelText("Description")).toHaveValue("Existing description");
    await user.clear(screen.getByLabelText("Title"));
    await user.type(screen.getByLabelText("Title"), "Phase 10");
    await user.type(screen.getByLabelText("Change reason"), "MSW component contract");
    const form = screen.getByLabelText("Title").closest("form");
    if (!form) throw new Error("Editor form missing");
    await user.click(within(form).getByRole("button", {name: "Update competition localisation"}));

    await waitFor(() => {
      expect(submittedBody).toMatchObject({
        expectedVersion: 7,
        changeReason: "MSW component contract",
        localization: {
          title: "Phase 10",
          description: "Existing description",
          examples: ["Preserved example"],
          warnings: [],
        },
      });
    });
  });
});
