// @generated from contracts/openapi/minduel-admin-v1.yaml; reviewed hand-maintained runtime.
// Contract-SHA256: 7f9edd61b4fc7637fdbc10a84ea6a98c50c83a9e73f45b289cf33c5f91e4ebe0

export type AdminResource = Record<string, unknown> & {
  id?: string;
  version?: number;
  lockVersion?: number;
};
export type OperationalView = Record<string, unknown>;

export type AdminRole =
  | "CONTENT_EDITOR"
  | "CONTENT_REVIEWER"
  | "MODERATOR"
  | "TRUST_SAFETY_LEAD"
  | "PRIVACY_OPERATOR"
  | "SUPPORT_AGENT"
  | "SYSTEM_ADMINISTRATOR"
  | "SECURITY_AUDITOR";

export type AdminPermission =
  | "CONTENT_READ"
  | "CONTENT_AUTHOR"
  | "CONTENT_APPROVE"
  | "CONTENT_PUBLISH"
  | "MODERATION_READ"
  | "MODERATION_INVESTIGATE"
  | "MODERATION_SANCTION"
  | "APPEAL_DECIDE"
  | "PRIVACY_READ"
  | "PRIVACY_WRITE"
  | "SUPPORT_READ"
  | "SUPPORT_WRITE"
  | "CONFIGURATION_READ"
  | "CONFIGURATION_WRITE"
  | "OPERATIONS_READ"
  | "OPERATIONS_WRITE"
  | "AUDIT_READ"
  | "RELEASE_EVIDENCE_READ"
  | "ACCESS_REVIEW_WRITE"
  | "RELEASE_EVIDENCE_WRITE";

export interface AdminSession {
  id: string;
  administratorId: string;
  displayName: string;
  roles: AdminRole[];
  createdAt: string;
  lastSeenAt: string;
  inactivityExpiresAt: string;
  expiresAt: string;
  stepUpSatisfied: boolean;
  stepUpExpiresAt: string | null;
  revokedAt: string | null;
}

export interface AdminSessionContext {
  session: AdminSession;
  permissions: AdminPermission[];
}

export interface AdminSessionIssued extends AdminSessionContext {
  token: string;
}

export interface AdminAssertionRequest {
  issuer: string;
  subject: string;
  assertion: string;
}

export interface ProblemDetail {
  type: string;
  title: string;
  status: number;
  code: string;
  correlationId: string;
}

export interface AuditEvent {
  id: string;
  occurredAt: string;
  actorType: string;
  actorId: string;
  action: string;
  objectType: string;
  objectId: string | null;
  purpose: string;
  outcome: string;
  correlationId: string;
  metadata?: Record<string, unknown>;
}

export interface AuditQuery {
  from: string;
  to: string;
  actorType?: string;
  actorId?: string;
  action?: string;
  objectType?: string;
  objectId?: string;
  outcome?: string;
  correlationId?: string;
  limit?: number;
}

export type ReleaseEvidenceStatus = "COLLECTED" | "PASSED" | "FAILED" | "WAIVED";

export interface ReleaseEvidence {
  id: string;
  releaseKey: string;
  evidenceType: string;
  title: string;
  status: ReleaseEvidenceStatus;
  sourceRef: string;
  summary: string;
  evidenceVersion: number;
  collectedBy: string;
  collectedAt: string;
  correlationId: string;
}

export interface AppendReleaseEvidenceRequest {
  releaseKey: string;
  evidenceType: string;
  title: string;
  status: ReleaseEvidenceStatus;
  sourceRef: string;
  summary: string;
  changeReason: string;
}

export const operationDefinitions = {
  authenticateLocalAdministrator: {method: "POST", path: "/auth/local"},
  stepUpAdministrator: {method: "POST", path: "/auth/step-up"},
  getCurrentAdministrator: {method: "GET", path: "/auth/me"},
  logoutAdministrator: {method: "POST", path: "/auth/logout"},
  listAdministratorSessions: {method: "GET", path: "/sessions"},
  revokeAdministratorSession: {method: "DELETE", path: "/sessions/{sessionId}"},
  createCompetitionDraft: {method: "POST", path: "/content/competitions/drafts"},
  listCompetitionVersions: {method: "GET", path: "/content/competitions"},
  listQuestionVersions: {method: "GET", path: "/content/questions"},
  listAssessmentPacks: {method: "GET", path: "/content/assessment-packs"},
  listContentReviewQueue: {method: "GET", path: "/content/review"},
  createQuestionDraft: {method: "POST", path: "/content/questions/drafts"},
  validateCatalogueImport: {method: "POST", path: "/content/imports/validate"},
  updateCompetitionLocalization: {
    method: "PUT",
    path: "/content/competitions/{resourceId}/localization",
  },
  updateCompetitionVector: {method: "PUT", path: "/content/competitions/{resourceId}/vector"},
  updateQuestionLocalization: {method: "PUT", path: "/content/questions/{resourceId}/localization"},
  updateQuestionAffinityTarget: {method: "PUT", path: "/content/questions/{resourceId}/target"},
  updateQuestionSourceAndLicense: {
    method: "PUT",
    path: "/content/questions/{resourceId}/source-license",
  },
  getContentVersion: {method: "GET", path: "/content/{kind}/{resourceId}"},
  diffContentVersions: {method: "GET", path: "/content/{kind}/diff"},
  submitContentForReview: {method: "POST", path: "/content/{kind}/{resourceId}/review"},
  approveContentVersion: {method: "POST", path: "/content/{kind}/{resourceId}/approve"},
  activateContentVersion: {method: "POST", path: "/content/{kind}/{resourceId}/activate"},
  suspendContentVersion: {method: "POST", path: "/content/{kind}/{resourceId}/suspend"},
  retireContentVersion: {method: "POST", path: "/content/{kind}/{resourceId}/retire"},
  listModerationReportQueue: {method: "GET", path: "/moderation/reports"},
  openModerationCase: {method: "POST", path: "/moderation/reports/{resourceId}/cases"},
  getModerationCase: {method: "GET", path: "/moderation/cases/{resourceId}"},
  transitionModerationCase: {method: "PATCH", path: "/moderation/cases/{resourceId}"},
  addModerationEvidenceMetadata: {method: "POST", path: "/moderation/cases/{resourceId}/evidence"},
  addModerationFinding: {method: "POST", path: "/moderation/cases/{resourceId}/findings"},
  createModerationAction: {method: "POST", path: "/moderation/cases/{resourceId}/actions"},
  issueModerationSanction: {method: "POST", path: "/moderation/cases/{resourceId}/sanctions"},
  linkModerationCase: {method: "POST", path: "/moderation/cases/{resourceId}/links"},
  listModerationAppeals: {method: "GET", path: "/moderation/appeals"},
  decideModerationAppeal: {method: "POST", path: "/moderation/appeals/{resourceId}/decision"},
  listPrivacyRequests: {method: "GET", path: "/privacy/requests"},
  getPrivacyRequest: {method: "GET", path: "/privacy/requests/{resourceId}"},
  updatePrivacyIdentityVerification: {
    method: "PATCH",
    path: "/privacy/requests/{resourceId}/verification",
  },
  startPrivacyRequestProcessing: {
    method: "POST",
    path: "/privacy/requests/{resourceId}/processing",
  },
  createPrivacyProcessorStep: {
    method: "POST",
    path: "/privacy/requests/{resourceId}/processor-steps",
  },
  updatePrivacyProcessorStep: {
    method: "PATCH",
    path: "/privacy/requests/{resourceId}/processor-steps/{childResourceId}",
  },
  createPrivacyRequestException: {
    method: "POST",
    path: "/privacy/requests/{resourceId}/exceptions",
  },
  resolvePrivacyRequestException: {
    method: "POST",
    path: "/privacy/requests/{resourceId}/exceptions/{childResourceId}/resolve",
  },
  completePrivacyRequest: {method: "POST", path: "/privacy/requests/{resourceId}/complete"},
  listPrivacyLegalHolds: {method: "GET", path: "/privacy/holds"},
  createPrivacyLegalHold: {method: "POST", path: "/privacy/holds"},
  reviewPrivacyLegalHold: {method: "POST", path: "/privacy/holds/{resourceId}/review"},
  releasePrivacyLegalHold: {method: "POST", path: "/privacy/holds/{resourceId}/release"},
  getSupportAccountProjection: {method: "GET", path: "/support/accounts/{resourceId}"},
  listSupportSafeSessions: {method: "GET", path: "/support/accounts/{resourceId}/sessions"},
  getSupportSafeTechnicalProjection: {
    method: "GET",
    path: "/support/accounts/{resourceId}/technical",
  },
  revokeParticipantSessions: {
    method: "POST",
    path: "/support/accounts/{resourceId}/revoke-sessions",
  },
  listRuntimeConfiguration: {method: "GET", path: "/configuration/runtime"},
  putRuntimeConfiguration: {method: "PUT", path: "/configuration/runtime/{configKey}"},
  listConsentPolicies: {method: "GET", path: "/configuration/consent-policies"},
  publishConsentPolicy: {method: "PUT", path: "/configuration/consent-policies/{policyType}"},
  listFeatureFlags: {method: "GET", path: "/configuration/feature-flags"},
  putFeatureFlag: {method: "PUT", path: "/configuration/feature-flags/{configKey}"},
  listKillSwitches: {method: "GET", path: "/configuration/kill-switches"},
  putKillSwitch: {method: "PUT", path: "/configuration/kill-switches/{configKey}"},
  getOperationsStatus: {method: "GET", path: "/operations/status"},
  getOperationsHealth: {method: "GET", path: "/operations/health"},
  getQueueSummary: {method: "GET", path: "/operations/queues"},
  getMediaSummary: {method: "GET", path: "/operations/media"},
  getRetentionJobStatus: {method: "GET", path: "/operations/retention-jobs"},
  changeAdmissionControls: {method: "POST", path: "/operations/admissions"},
  listAuditEvents: {method: "GET", path: "/audit/events"},
  exportAuditEvents: {method: "GET", path: "/audit/events/export"},
  getAuditEvent: {method: "GET", path: "/audit/events/{eventId}"},
  listAccessReviews: {method: "GET", path: "/access-reviews"},
  recordAccessReviewDecision: {method: "POST", path: "/access-reviews"},
  listReleaseEvidence: {method: "GET", path: "/release-evidence"},
  submitReleaseEvidence: {method: "POST", path: "/release-evidence"},
  getReleaseEvidence: {method: "GET", path: "/release-evidence/{evidenceId}"},
} as const;

export type AdminOperationId = keyof typeof operationDefinitions;

export interface InvokeOptions {
  path?: Record<string, string>;
  query?: Record<string, string | number | boolean | undefined>;
  body?: unknown;
  purpose?: string;
  headers?: Record<string, string>;
  responseType?: "json" | "text";
}

export interface AdminApiClientOptions {
  baseUrl?: string;
  getAccessToken: () => string | null;
  fetchImpl?: typeof fetch;
  onUnauthorized?: () => void;
}

export class AdminApiError extends Error {
  constructor(public readonly problem: ProblemDetail) {
    super(problem.title);
  }
}

export class AdminApiClient {
  private readonly baseUrl: string;
  private readonly getAccessToken: () => string | null;
  private readonly fetchImpl: typeof fetch;
  private readonly onUnauthorized: (() => void) | undefined;

  constructor(options: AdminApiClientOptions) {
    this.baseUrl = (options.baseUrl ?? "/admin/v1").replace(/\/$/, "");
    this.getAccessToken = options.getAccessToken;
    this.fetchImpl = options.fetchImpl ?? globalThis.fetch.bind(globalThis);
    this.onUnauthorized = options.onUnauthorized;
  }

  async invoke<T = AdminResource>(
    operation: AdminOperationId,
    options: InvokeOptions = {},
  ): Promise<T> {
    const definition = operationDefinitions[operation];
    let path: string = definition.path;
    for (const [name, value] of Object.entries(options.path ?? {})) {
      path = path.replace(`{${name}}`, encodeURIComponent(value));
    }
    if (path.includes("{")) throw new Error(`Missing path parameter for ${operation}`);
    const url = new URL(
      `${this.baseUrl}${path}`,
      globalThis.location?.origin ?? "http://localhost",
    );
    for (const [name, value] of Object.entries(options.query ?? {})) {
      if (value !== undefined) url.searchParams.set(name, String(value));
    }
    const headers = new Headers({
      Accept: options.responseType === "text" ? "text/csv" : "application/json",
    });
    const token = this.getAccessToken();
    if (token) headers.set("Authorization", `Bearer ${token}`);
    if (options.purpose) headers.set("X-Admin-Purpose", options.purpose);
    for (const [name, value] of Object.entries(options.headers ?? {})) {
      if (!/^X-[A-Za-z0-9-]{1,80}$/i.test(name)) {
        throw new Error("Unsupported administrator extension header: " + name);
      }
      headers.set(name, value);
    }
    if (options.body !== undefined) headers.set("Content-Type", "application/json");
    const request: RequestInit = {
      method: definition.method,
      headers,
    };
    if (options.body !== undefined) request.body = JSON.stringify(options.body);
    const response = await this.fetchImpl(url, request);
    if (!response.ok) {
      if (response.status === 401) this.onUnauthorized?.();
      const problem = (await response.json()) as ProblemDetail;
      throw new AdminApiError(problem);
    }
    if (response.status === 204) return undefined as T;
    return (options.responseType === "text" ? response.text() : response.json()) as Promise<T>;
  }

  authenticate(body: AdminAssertionRequest) {
    return this.invoke<AdminSessionIssued>("authenticateLocalAdministrator", {body});
  }

  currentAdministrator() {
    return this.invoke<AdminSessionContext>("getCurrentAdministrator");
  }

  stepUp(body: AdminAssertionRequest) {
    return this.invoke<AdminSessionContext>("stepUpAdministrator", {body});
  }

  logout() {
    return this.invoke<void>("logoutAdministrator");
  }

  getOperationsStatus(purpose: string) {
    return this.invoke<OperationalView>("getOperationsStatus", {purpose});
  }
  getOperationsHealth(purpose: string) {
    return this.invoke<OperationalView>("getOperationsHealth", {purpose});
  }
  getQueueSummary(purpose: string) {
    return this.invoke<OperationalView>("getQueueSummary", {purpose});
  }
  getMediaSummary(purpose: string) {
    return this.invoke<OperationalView>("getMediaSummary", {purpose});
  }
  getRetentionJobStatus(purpose: string) {
    return this.invoke<OperationalView>("getRetentionJobStatus", {purpose});
  }
  listAuditEvents(purpose: string, query: AuditQuery) {
    return this.invoke<AuditEvent[]>("listAuditEvents", {purpose, query: {...query}});
  }
  exportAuditEvents(purpose: string, query: Omit<AuditQuery, "limit">) {
    return this.invoke<string>("exportAuditEvents", {
      purpose,
      query: {...query},
      responseType: "text",
    });
  }
  listReleaseEvidence(
    purpose: string,
    query: {releaseKey?: string; status?: ReleaseEvidenceStatus; limit?: number} = {},
  ) {
    return this.invoke<ReleaseEvidence[]>("listReleaseEvidence", {purpose, query});
  }
  getReleaseEvidence(purpose: string, evidenceId: string) {
    return this.invoke<ReleaseEvidence>("getReleaseEvidence", {purpose, path: {evidenceId}});
  }
  submitReleaseEvidence(purpose: string, body: AppendReleaseEvidenceRequest) {
    return this.invoke<ReleaseEvidence>("submitReleaseEvidence", {purpose, body});
  }
}
