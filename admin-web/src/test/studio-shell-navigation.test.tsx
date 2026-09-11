import {render, screen, waitFor} from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import {http, HttpResponse} from "msw";
import {setupServer} from "msw/node";
import {MemoryRouter, Outlet, Route, Routes} from "react-router";
import {ProtectedShell} from "../features/studio/StudioShell";
import {StudioProvider} from "../features/studio/StudioContext";

const server = setupServer(
  http.get("*/v1/status", () =>
    HttpResponse.json({
      maintenanceMode: false,
      degradedFeatures: [],
      minimumProtocolVersion: "1.0",
      serverTime: "2026-09-10T08:00:00Z",
      messageKey: "status.operational",
    }),
  ),
  http.get("*/admin/v1/auth/me", () =>
    HttpResponse.json({
      session: {
        id: "session-1",
        administratorId: "admin-1",
        displayName: "Local test administrator",
        roles: ["SYSTEM_ADMINISTRATOR"],
        createdAt: "2026-09-10T08:00:00Z",
        lastSeenAt: "2026-09-10T08:00:00Z",
        inactivityExpiresAt: "2026-09-10T08:30:00Z",
        expiresAt: "2026-09-10T16:00:00Z",
        stepUpSatisfied: false,
        stepUpExpiresAt: null,
        revokedAt: null,
      },
      permissions: [
        "CONTENT_READ",
        "MODERATION_READ",
        "PRIVACY_READ",
        "SUPPORT_READ",
        "CONFIGURATION_READ",
        "AUDIT_READ",
        "RELEASE_EVIDENCE_READ",
        "OPERATIONS_READ",
      ],
    }),
  ),
);

beforeAll(() => {
  server.listen({onUnhandledRequest: "error"});
});
afterEach(() => {
  server.resetHandlers();
  window.sessionStorage.clear();
});
afterAll(() => {
  server.close();
});

function Page() {
  return <Outlet />;
}

describe("management sidebar", () => {
  it("keeps only the active page section expanded and omits the administrator card", async () => {
    window.sessionStorage.setItem("minduel-admin-session-token", "test-token");
    const user = userEvent.setup();

    render(
      <MemoryRouter initialEntries={["/content/questions"]}>
        <StudioProvider>
          <Routes>
            <Route element={<ProtectedShell />}>
              <Route element={<Page />} path="content/questions" />
              <Route element={<Page />} path="moderation/reports" />
            </Route>
          </Routes>
        </StudioProvider>
      </MemoryRouter>,
    );

    const content = await screen.findByRole("button", {name: "Content"});
    const moderation = screen.getByRole("button", {name: "Trust & Safety"});
    expect(content).toHaveAttribute("aria-expanded", "true");
    expect(moderation).toHaveAttribute("aria-expanded", "false");
    expect(screen.queryByText("Local test administrator")).not.toBeInTheDocument();
    expect(await screen.findByRole("button", {name: "Backend status: Connected"})).toHaveClass(
      "topbar-status--connected",
    );
    expect(screen.queryByText("Authoritative local data")).not.toBeInTheDocument();
    expect(screen.queryByRole("button", {name: "Establish step-up"})).not.toBeInTheDocument();
    expect(screen.queryByRole("button", {name: "Sign out"})).not.toBeInTheDocument();

    const profileButton = screen.getByRole("button", {
      name: "Open profile menu for Local test administrator",
    });
    await user.click(profileButton);
    expect(profileButton).toHaveAttribute("aria-expanded", "true");
    expect(screen.getByRole("menu", {name: "Profile"})).toBeVisible();
    expect(screen.getByRole("menuitem", {name: "Sign out"})).toBeVisible();

    await user.keyboard("{Escape}");
    expect(profileButton).toHaveAttribute("aria-expanded", "false");
    expect(screen.queryByRole("menu", {name: "Profile"})).not.toBeInTheDocument();

    await user.click(moderation);
    expect(content).toHaveAttribute("aria-expanded", "false");
    expect(moderation).toHaveAttribute("aria-expanded", "true");

    await user.click(screen.getByRole("link", {name: "Reports"}));
    await waitFor(() => {
      expect(moderation).toHaveAttribute("aria-expanded", "true");
      expect(content).toHaveAttribute("aria-expanded", "false");
    });
  });

  it("shows a red disconnected state and retries when selected", async () => {
    server.use(http.get("*/v1/status", () => HttpResponse.error()));
    window.sessionStorage.setItem("minduel-admin-session-token", "test-token");
    const user = userEvent.setup();

    render(
      <MemoryRouter initialEntries={["/content/questions"]}>
        <StudioProvider>
          <Routes>
            <Route element={<ProtectedShell />}>
              <Route element={<Page />} path="content/questions" />
            </Route>
          </Routes>
        </StudioProvider>
      </MemoryRouter>,
    );

    const disconnected = await screen.findByRole("button", {
      name: "Backend status: Disconnected",
    });
    expect(disconnected).toHaveClass("topbar-status--disconnected");

    server.use(http.get("*/v1/status", () => HttpResponse.json({maintenanceMode: false})));
    await user.click(disconnected);
    expect(await screen.findByRole("button", {name: "Backend status: Connected"})).toHaveClass(
      "topbar-status--connected",
    );
  });
});
