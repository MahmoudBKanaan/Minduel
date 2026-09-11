import type {ReactNode} from "react";
import {createBrowserRouter, Navigate, RouterProvider} from "react-router";
import {LoginPage, MfaPage} from "../features/studio/AuthPages";
import {routePermissions} from "../features/studio/navigation";
import {RequirePermission} from "../features/studio/RouteAccess";
import {ProtectedShell} from "../features/studio/StudioShell";
import type {AdminPermission} from "../api/admin-generated";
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
  FeatureFlagsPage,
  ConsentPoliciesPage,
  KillSwitchesPage,
  RuntimeConfigurationPage,
  SessionSupportPage,
  SupportAccountLookupPage,
  TechnicalStatePage,
} from "../features/studio/pages/SupportConfigurationPages";
import {OperationsPage} from "../features/studio/pages/OperationsPage";
import {OperationsConsolePage} from "../features/studio/pages/OperationsConsolePage";

function permit(permissions: readonly AdminPermission[], page: ReactNode) {
  return <RequirePermission permissions={permissions}>{page}</RequirePermission>;
}

const router = createBrowserRouter([
  {path: "/", element: <Navigate replace to="/login" />},
  {path: "/login", element: <LoginPage />},
  {path: "/mfa", element: <MfaPage />},
  {
    element: <ProtectedShell />,
    children: [
      {path: "/overview", element: permit(routePermissions.overview, <OperationsPage />)},
      {
        path: "/operations/console",
        element: permit(routePermissions.console, <OperationsConsolePage />),
      },
      {
        path: "/content/competitions",
        element: permit(routePermissions.content, <CompetitionListPage />),
      },
      {
        path: "/content/competitions/:id",
        element: permit(routePermissions.content, <CompetitionEditorPage />),
      },
      {
        path: "/content/questions",
        element: permit(routePermissions.content, <QuestionListPage />),
      },
      {
        path: "/content/questions/:id",
        element: permit(routePermissions.content, <QuestionEditorPage />),
      },
      {
        path: "/content/assessment-pack",
        element: permit(routePermissions.content, <AssessmentPackPage />),
      },
      {
        path: "/content/review",
        element: permit(routePermissions.content, <ContentReviewPage />),
      },
      {
        path: "/moderation/reports",
        element: permit(routePermissions.moderation, <ReportQueuePage />),
      },
      {
        path: "/moderation/reports/:id",
        element: permit(routePermissions.moderation, <ModerationCasePage />),
      },
      {
        path: "/moderation/appeals",
        element: permit(routePermissions.moderation, <AppealQueuePage />),
      },
      {
        path: "/privacy/requests",
        element: permit(routePermissions.privacy, <PrivacyRequestQueuePage />),
      },
      {
        path: "/privacy/exports/:id",
        element: permit(routePermissions.privacy, <ExportRequestPage />),
      },
      {
        path: "/privacy/deletions/:id",
        element: permit(routePermissions.privacy, <DeletionRequestPage />),
      },
      {
        path: "/privacy/processors/:id",
        element: permit(routePermissions.privacy, <ProcessorOperationPage />),
      },
      {
        path: "/privacy/legal-holds",
        element: permit(routePermissions.privacy, <LegalHoldPage />),
      },
      {
        path: "/support/accounts",
        element: permit(routePermissions.support, <SupportAccountLookupPage />),
      },
      {
        path: "/support/sessions/:id",
        element: permit(routePermissions.support, <SessionSupportPage />),
      },
      {
        path: "/support/technical/:id",
        element: permit(routePermissions.support, <TechnicalStatePage />),
      },
      {
        path: "/configuration/feature-flags",
        element: permit(routePermissions.system, <FeatureFlagsPage />),
      },
      {
        path: "/configuration/kill-switches",
        element: permit(routePermissions.system, <KillSwitchesPage />),
      },
      {
        path: "/configuration/runtime",
        element: permit(routePermissions.system, <RuntimeConfigurationPage />),
      },
      {
        path: "/configuration/consent-policies",
        element: permit(routePermissions.system, <ConsentPoliciesPage />),
      },
      {path: "/audit", element: permit(routePermissions.audit, <AuditSearchPage />)},
      {path: "/audit/:id", element: permit(routePermissions.audit, <AuditDetailPage />)},
      {path: "/release/gates", element: permit(routePermissions.release, <ReleaseGatesPage />)},
      {
        path: "/release/evidence/:id",
        element: permit(routePermissions.release, <ReleaseEvidencePage />),
      },
    ],
  },
  {path: "*", element: <Navigate replace to="/overview" />},
]);

export function Router() {
  return <RouterProvider router={router} />;
}
