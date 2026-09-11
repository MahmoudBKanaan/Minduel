/**
 * Ticket 2345 — axe tests on every admin-web route and modal in English and Arabic.
 */
import {render} from "@testing-library/react";
import {MemoryRouter, Route, Routes} from "react-router";
import {axe} from "vitest-axe";
import {beforeEach, describe, expect, it} from "vitest";
import {LoginPage, MfaPage} from "../features/studio/AuthPages";
import {MinduelQueryClientProvider} from "../app/QueryClientProvider";
import {StudioProvider, useStudio} from "../features/studio/StudioContext";
import {OperationsPage} from "../features/studio/pages/OperationsPage";
import {
  AssessmentPackPage,
  CompetitionEditorPage,
  CompetitionListPage,
  ContentReviewPage,
  QuestionEditorPage,
  QuestionListPage,
} from "../features/studio/pages/ContentPages";
import {
  AppealQueuePage,
  DeletionRequestPage,
  ExportRequestPage,
  LegalHoldPage,
  ModerationCasePage,
  PrivacyRequestQueuePage,
  ProcessorOperationPage,
  ReportQueuePage,
} from "../features/studio/pages/ModerationPrivacyPages";
import {
  ConsentPoliciesPage,
  FeatureFlagsPage,
  KillSwitchesPage,
  RuntimeConfigurationPage,
  SessionSupportPage,
  SupportAccountLookupPage,
  TechnicalStatePage,
} from "../features/studio/pages/SupportConfigurationPages";
import {
  AuditDetailPage,
  AuditSearchPage,
  ReleaseEvidencePage,
  ReleaseGatesPage,
} from "../features/studio/pages/AuditReleasePages";
import {Card, Dialog, SideSheet} from "../components/Primitives";
import type {Locale} from "../features/studio/types";
import {useEffect, type ReactNode} from "react";

const ROUTES: {path: string; element: ReactNode; name: string}[] = [
  {path: "/login", element: <LoginPage />, name: "login"},
  {path: "/mfa", element: <MfaPage />, name: "mfa"},
  {path: "/overview", element: <OperationsPage />, name: "overview"},
  {path: "/content/competitions", element: <CompetitionListPage />, name: "competitions"},
  {path: "/content/competitions/1", element: <CompetitionEditorPage />, name: "competition-editor"},
  {path: "/content/questions/1", element: <QuestionEditorPage />, name: "question-editor"},
  {path: "/content/questions", element: <QuestionListPage />, name: "questions"},
  {path: "/content/assessment-pack", element: <AssessmentPackPage />, name: "assessment-pack"},
  {path: "/content/review", element: <ContentReviewPage />, name: "content-review"},
  {path: "/moderation/reports", element: <ReportQueuePage />, name: "reports"},
  {path: "/moderation/reports/1", element: <ModerationCasePage />, name: "moderation-case"},
  {path: "/moderation/appeals", element: <AppealQueuePage />, name: "appeals"},
  {path: "/privacy/requests", element: <PrivacyRequestQueuePage />, name: "privacy-requests"},
  {path: "/privacy/exports/1", element: <ExportRequestPage />, name: "export-request"},
  {path: "/privacy/deletions/1", element: <DeletionRequestPage />, name: "deletion-request"},
  {path: "/privacy/processors/1", element: <ProcessorOperationPage />, name: "processor"},
  {path: "/privacy/legal-holds", element: <LegalHoldPage />, name: "legal-holds"},
  {path: "/support/accounts", element: <SupportAccountLookupPage />, name: "support-accounts"},
  {path: "/support/sessions/1", element: <SessionSupportPage />, name: "session-support"},
  {path: "/support/technical/1", element: <TechnicalStatePage />, name: "technical-state"},
  {path: "/configuration/feature-flags", element: <FeatureFlagsPage />, name: "feature-flags"},
  {path: "/configuration/kill-switches", element: <KillSwitchesPage />, name: "kill-switches"},
  {path: "/configuration/runtime", element: <RuntimeConfigurationPage />, name: "runtime"},
  {
    path: "/configuration/consent-policies",
    element: <ConsentPoliciesPage />,
    name: "consent-policies",
  },
  {path: "/audit", element: <AuditSearchPage />, name: "audit"},
  {path: "/audit/1", element: <AuditDetailPage />, name: "audit-detail"},
  {path: "/release/gates", element: <ReleaseGatesPage />, name: "release-gates"},
  {path: "/release/evidence/1", element: <ReleaseEvidencePage />, name: "release-evidence"},
];

function LocaleBootstrap({locale, children}: {locale: Locale; children: ReactNode}) {
  const {setLocale} = useStudio();
  useEffect(() => {
    setLocale(locale);
  }, [locale, setLocale]);
  return children;
}

function renderWithLocale(locale: Locale, path: string, element: ReactNode) {
  return render(
    <MinduelQueryClientProvider>
      <StudioProvider>
        <LocaleBootstrap locale={locale}>
          <MemoryRouter initialEntries={[path]}>
            <Routes>
              <Route path={path} element={element} />
              <Route path="*" element={element} />
            </Routes>
          </MemoryRouter>
        </LocaleBootstrap>
      </StudioProvider>
    </MinduelQueryClientProvider>,
  );
}

async function expectNoAxeViolations(container: HTMLElement) {
  const results = await axe(container);
  expect(results.violations).toEqual([]);
}

describe.each([["en"], ["ar"]] as const)("admin-web axe routes (%s) — ticket 2345", (locale) => {
  beforeEach(() => {
    try {
      window.sessionStorage.setItem("minduel-admin-demo-session", "authenticated");
    } catch {
      // ignore
    }
  });

  it.each(ROUTES.map((r) => [r.name, r.path, r.element] as const))(
    "route %s has no axe violations",
    async (_name, path, element) => {
      const {container} = renderWithLocale(locale, path, element);
      document.documentElement.lang = locale;
      document.documentElement.dir = locale === "ar" ? "rtl" : "ltr";
      await expectNoAxeViolations(container);
    },
  );
});

describe.each([["en"], ["ar"]] as const)("admin-web axe modals (%s) — ticket 2345", (locale) => {
  it("Dialog has no axe violations", async () => {
    const {container} = render(
      <StudioProvider>
        <LocaleBootstrap locale={locale}>
          <Dialog
            confirmLabel="Confirm"
            description="Dialog body for accessibility scan."
            onClose={() => undefined}
            onConfirm={() => undefined}
            open
            title="Test dialog"
          >
            <p>Additional dialog content.</p>
          </Dialog>
        </LocaleBootstrap>
      </StudioProvider>,
    );
    document.documentElement.lang = locale;
    document.documentElement.dir = locale === "ar" ? "rtl" : "ltr";
    await expectNoAxeViolations(container);
  });

  it("SideSheet has no axe violations", async () => {
    const {container} = render(
      <StudioProvider>
        <LocaleBootstrap locale={locale}>
          <SideSheet onClose={() => undefined} open title="Filters">
            <Card>
              <label htmlFor="filter-q">Query</label>
              <input id="filter-q" name="q" type="search" />
            </Card>
          </SideSheet>
        </LocaleBootstrap>
      </StudioProvider>,
    );
    document.documentElement.lang = locale;
    document.documentElement.dir = locale === "ar" ? "rtl" : "ltr";
    await expectNoAxeViolations(container);
  });
});
