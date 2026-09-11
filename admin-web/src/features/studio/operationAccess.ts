import {
  operationDefinitions,
  type AdminOperationId,
  type AdminPermission,
} from "../../api/admin-generated";

const authenticationFlow = new Set<AdminOperationId>([
  "authenticateLocalAdministrator",
  "stepUpAdministrator",
  "getCurrentAdministrator",
  "logoutAdministrator",
]);

const authenticatedOnly = new Set<AdminOperationId>([
  "listAdministratorSessions",
  "revokeAdministratorSession",
]);

const permissionGroups: readonly (readonly [AdminPermission, readonly AdminOperationId[]])[] = [
  [
    "CONTENT_READ",
    [
      "listCompetitionVersions",
      "listQuestionVersions",
      "listAssessmentPacks",
      "listContentReviewQueue",
      "getContentVersion",
      "diffContentVersions",
    ],
  ],
  [
    "CONTENT_AUTHOR",
    [
      "createCompetitionDraft",
      "createQuestionDraft",
      "validateCatalogueImport",
      "updateCompetitionLocalization",
      "updateCompetitionVector",
      "updateQuestionLocalization",
      "updateQuestionAffinityTarget",
      "updateQuestionSourceAndLicense",
      "submitContentForReview",
    ],
  ],
  ["CONTENT_APPROVE", ["approveContentVersion"]],
  ["CONTENT_PUBLISH", ["activateContentVersion", "suspendContentVersion", "retireContentVersion"]],
  ["MODERATION_READ", ["listModerationReportQueue", "getModerationCase", "listModerationAppeals"]],
  [
    "MODERATION_INVESTIGATE",
    [
      "openModerationCase",
      "transitionModerationCase",
      "addModerationEvidenceMetadata",
      "addModerationFinding",
      "createModerationAction",
      "linkModerationCase",
    ],
  ],
  ["MODERATION_SANCTION", ["issueModerationSanction"]],
  ["APPEAL_DECIDE", ["decideModerationAppeal"]],
  ["PRIVACY_READ", ["listPrivacyRequests", "getPrivacyRequest", "listPrivacyLegalHolds"]],
  [
    "PRIVACY_WRITE",
    [
      "updatePrivacyIdentityVerification",
      "startPrivacyRequestProcessing",
      "createPrivacyProcessorStep",
      "updatePrivacyProcessorStep",
      "createPrivacyRequestException",
      "resolvePrivacyRequestException",
      "completePrivacyRequest",
      "createPrivacyLegalHold",
      "reviewPrivacyLegalHold",
      "releasePrivacyLegalHold",
    ],
  ],
  [
    "SUPPORT_READ",
    ["getSupportAccountProjection", "listSupportSafeSessions", "getSupportSafeTechnicalProjection"],
  ],
  ["SUPPORT_WRITE", ["revokeParticipantSessions"]],
  [
    "CONFIGURATION_READ",
    ["listRuntimeConfiguration", "listFeatureFlags", "listKillSwitches", "listConsentPolicies"],
  ],
  [
    "CONFIGURATION_WRITE",
    ["putRuntimeConfiguration", "putFeatureFlag", "putKillSwitch", "publishConsentPolicy"],
  ],
  [
    "OPERATIONS_READ",
    [
      "getOperationsStatus",
      "getOperationsHealth",
      "getQueueSummary",
      "getMediaSummary",
      "getRetentionJobStatus",
    ],
  ],
  ["OPERATIONS_WRITE", ["changeAdmissionControls"]],
  ["AUDIT_READ", ["listAuditEvents", "exportAuditEvents", "getAuditEvent", "listAccessReviews"]],
  ["ACCESS_REVIEW_WRITE", ["recordAccessReviewDecision"]],
  ["RELEASE_EVIDENCE_READ", ["listReleaseEvidence", "getReleaseEvidence"]],
  ["RELEASE_EVIDENCE_WRITE", ["submitReleaseEvidence"]],
];

const operationPermissions = new Map<AdminOperationId, AdminPermission>();
for (const [permission, operations] of permissionGroups) {
  for (const operation of operations) operationPermissions.set(operation, permission);
}

export const stepUpOperations = new Set<AdminOperationId>([
  "revokeAdministratorSession",
  "approveContentVersion",
  "activateContentVersion",
  "suspendContentVersion",
  "retireContentVersion",
  "createModerationAction",
  "issueModerationSanction",
  "decideModerationAppeal",
  "completePrivacyRequest",
  "createPrivacyLegalHold",
  "releasePrivacyLegalHold",
  "revokeParticipantSessions",
  "putRuntimeConfiguration",
  "putFeatureFlag",
  "putKillSwitch",
  "publishConsentPolicy",
  "changeAdmissionControls",
  "recordAccessReviewDecision",
  "submitReleaseEvidence",
]);

export const consoleOperationIds = (Object.keys(operationDefinitions) as AdminOperationId[]).filter(
  (operation) => !authenticationFlow.has(operation),
);

export function requiredPermission(operation: AdminOperationId): AdminPermission | null {
  if (authenticatedOnly.has(operation)) return null;
  return operationPermissions.get(operation) ?? null;
}

export function operationIsClassified(operation: AdminOperationId): boolean {
  return (
    authenticationFlow.has(operation) ||
    authenticatedOnly.has(operation) ||
    operationPermissions.has(operation)
  );
}

export function canAccessOperation(
  operation: AdminOperationId,
  permissions: readonly AdminPermission[],
): boolean {
  const required = requiredPermission(operation);
  return required === null || permissions.includes(required);
}

export function operationCategory(operation: AdminOperationId): string {
  const path = operationDefinitions[operation].path;
  return path.split("/").find(Boolean) ?? "administration";
}
