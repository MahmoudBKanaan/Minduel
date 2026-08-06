/**
 * Ticket 2373: Assessment pack page displays CANDIDATE, PILOT, CALIBRATED,
 * PRODUCTION_APPROVED prominently.
 */
import {render, screen} from "@testing-library/react";
import {MemoryRouter} from "react-router";
import {describe, expect, it, vi} from "vitest";
import {AssessmentPackPage} from "../features/studio/pages/ContentPages";
import {ACP1_APPROVAL_STATES, acp1PackMeta, acp1StatusTone} from "../features/studio/data";

vi.mock("../features/studio/StudioContext", () => ({
  useStudio: () => ({
    notify: vi.fn(),
    t: (key: string) => key,
    locale: "en",
    role: "CONTENT_REVIEWER",
  }),
}));

describe("ACP-1 approval status display", () => {
  it("exposes all four lifecycle labels in data contract", () => {
    expect([...ACP1_APPROVAL_STATES]).toEqual([
      "CANDIDATE",
      "PILOT",
      "CALIBRATED",
      "PRODUCTION_APPROVED",
    ]);
    expect(acp1StatusTone("CANDIDATE")).toBe("critical");
    expect(acp1StatusTone("PILOT")).toBe("warning");
    expect(acp1StatusTone("CALIBRATED")).toBe("info");
    expect(acp1StatusTone("PRODUCTION_APPROVED")).toBe("positive");
  });

  it("renders prominent status banner with every state and current candidate", () => {
    render(
      <MemoryRouter>
        <AssessmentPackPage />
      </MemoryRouter>,
    );

    expect(screen.getByTestId("acp1-status-banner")).toBeInTheDocument();
    expect(screen.getByTestId("acp1-status-strip")).toBeInTheDocument();
    for (const state of ACP1_APPROVAL_STATES) {
      expect(screen.getByTestId(`acp1-status-${state}`)).toHaveTextContent(state);
    }
    expect(screen.getByTestId("acp1-current-status")).toHaveTextContent(acp1PackMeta.approvalState);
    expect(screen.getByTestId("acp1-header-status")).toHaveTextContent("CANDIDATE");
    expect(screen.getByText(/Production publication blocked/i)).toBeInTheDocument();
  });
});
