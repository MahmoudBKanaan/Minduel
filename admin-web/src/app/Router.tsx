import type {ReactNode} from "react";
import {createBrowserRouter, Navigate, RouterProvider} from "react-router";
import {LoginPage, MfaPage} from "../features/studio/AuthPages";
import {routeRoles} from "../features/studio/navigation";
import {RequireRole} from "../features/studio/RouteAccess";
import {ProtectedShell} from "../features/studio/StudioShell";
import type {Role} from "../features/studio/types";
import {
  AuditDetailPage,
  AuditSearchPage,
  ReleaseEvidencePage,
  ReleaseGatesPage,
} from "../features/studio/pages/AuditReleasePages";
import {
  AssessmentPackPage,
  CompetitionEditorPage,
  CompetitionListPage,
  ContentReviewPage,
  QuestionEditorPage,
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
  FeatureFlagsPage,
  KillSwitchesPage,
  RuntimeConfigurationPage,
  SessionSupportPage,
  SupportAccountLookupPage,
  TechnicalStatePage,
} from "../features/studio/pages/SupportConfigurationPages";
import {OperationsPage} from "../features/studio/pages/OperationsPage";

function permit(roles: readonly Role[], page: ReactNode) {
  return <RequireRole roles={roles}>{page}</RequireRole>;
}

const router = createBrowserRouter([
  {path: "/", element: <Navigate replace to="/login" />},
  {path: "/login", element: <LoginPage />},
  {path: "/mfa", element: <MfaPage />},
  {
    element: <ProtectedShell />,
    children: [
      {path: "/overview", element: permit(routeRoles.overview, <OperationsPage />)},
      {
        path: "/content/competitions",
        element: permit(routeRoles.content, <CompetitionListPage />),
      },
      {
        path: "/content/competitions/:id",
        element: permit(routeRoles.content, <CompetitionEditorPage />),
      },
      {
        path: "/content/questions/:id",
        element: permit(routeRoles.content, <QuestionEditorPage />),
      },
      {
        path: "/content/assessment-pack",
        element: permit(routeRoles.content, <AssessmentPackPage />),
      },
      {
        path: "/content/review",
        element: permit(routeRoles.content, <ContentReviewPage />),
      },
      {
        path: "/moderation/reports",
        element: permit(routeRoles.moderation, <ReportQueuePage />),
      },
      {
        path: "/moderation/reports/:id",
        element: permit(routeRoles.moderation, <ModerationCasePage />),
      },
      {
        path: "/moderation/appeals",
        element: permit(routeRoles.moderation, <AppealQueuePage />),
      },
      {
        path: "/privacy/requests",
        element: permit(routeRoles.privacy, <PrivacyRequestQueuePage />),
      },
      {
        path: "/privacy/exports/:id",
        element: permit(routeRoles.privacy, <ExportRequestPage />),
      },
      {
        path: "/privacy/deletions/:id",
        element: permit(routeRoles.privacy, <DeletionRequestPage />),
      },
      {
        path: "/privacy/processors/:id",
        element: permit(routeRoles.privacy, <ProcessorOperationPage />),
      },
      {
        path: "/privacy/legal-holds",
        element: permit(routeRoles.privacy, <LegalHoldPage />),
      },
      {
        path: "/support/accounts",
        element: permit(routeRoles.support, <SupportAccountLookupPage />),
      },
      {
        path: "/support/sessions/:id",
        element: permit(routeRoles.support, <SessionSupportPage />),
      },
      {
        path: "/support/technical/:id",
        element: permit(routeRoles.support, <TechnicalStatePage />),
      },
      {
        path: "/configuration/feature-flags",
        element: permit(routeRoles.system, <FeatureFlagsPage />),
      },
      {
        path: "/configuration/kill-switches",
        element: permit(routeRoles.system, <KillSwitchesPage />),
      },
      {
        path: "/configuration/runtime",
        element: permit(routeRoles.system, <RuntimeConfigurationPage />),
      },
      {path: "/audit", element: permit(routeRoles.audit, <AuditSearchPage />)},
      {path: "/audit/:id", element: permit(routeRoles.audit, <AuditDetailPage />)},
      {path: "/release/gates", element: permit(routeRoles.audit, <ReleaseGatesPage />)},
      {
        path: "/release/evidence/:id",
        element: permit(routeRoles.audit, <ReleaseEvidencePage />),
      },
    ],
  },
  {path: "*", element: <Navigate replace to="/overview" />},
]);

export function Router() {
  return <RouterProvider router={router} />;
}
