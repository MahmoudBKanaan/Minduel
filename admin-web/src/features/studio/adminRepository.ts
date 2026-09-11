import {useMemo} from "react";
import type {
  AdminApiClient,
  AdminOperationId,
  AdminResource,
  AuditEvent,
  AuditQuery,
  InvokeOptions,
} from "../../api/admin-generated";
import {useStudio} from "./StudioContext";

export class AdminRepository {
  constructor(private readonly api: AdminApiClient) {}

  operations(purpose: string) {
    return this.api.getOperationsStatus(purpose);
  }
  competitionVersions(purpose: string) {
    return this.api.invoke<AdminResource[]>("listCompetitionVersions", {purpose});
  }
  contentVersion(purpose: string, kind: "COMPETITION" | "QUESTION", id: string) {
    return this.api.invoke("getContentVersion", {
      purpose,
      path: {kind, resourceId: id},
    });
  }
  assessmentPacks(purpose: string) {
    return this.api.invoke<AdminResource[]>("listAssessmentPacks", {purpose});
  }
  reviewQueue(purpose: string) {
    return this.api.invoke<AdminResource[]>("listContentReviewQueue", {purpose});
  }
  reports(purpose: string) {
    return this.api.invoke<AdminResource[]>("listModerationReportQueue", {purpose});
  }
  moderationCase(purpose: string, id: string) {
    return this.api.invoke("getModerationCase", {purpose, path: {resourceId: id}});
  }
  appeals(purpose: string) {
    return this.api.invoke<AdminResource[]>("listModerationAppeals", {purpose});
  }
  privacyRequests(purpose: string) {
    return this.api.invoke<AdminResource[]>("listPrivacyRequests", {purpose});
  }
  privacyRequest(purpose: string, id: string) {
    return this.api.invoke("getPrivacyRequest", {purpose, path: {resourceId: id}});
  }
  legalHolds(purpose: string) {
    return this.api.invoke<AdminResource[]>("listPrivacyLegalHolds", {purpose});
  }
  supportAccount(purpose: string, id: string) {
    return this.api.invoke("getSupportAccountProjection", {
      purpose,
      path: {resourceId: id},
    });
  }
  supportSessions(purpose: string, id: string) {
    return this.api.invoke<AdminResource[]>("listSupportSafeSessions", {
      purpose,
      path: {resourceId: id},
    });
  }
  supportTechnical(purpose: string, id: string) {
    return this.api.invoke("getSupportSafeTechnicalProjection", {
      purpose,
      path: {resourceId: id},
    });
  }
  featureFlags(purpose: string) {
    return this.api.invoke<AdminResource[]>("listFeatureFlags", {
      purpose,
      query: {environment: "LOCAL"},
    });
  }
  killSwitches(purpose: string) {
    return this.api.invoke<AdminResource[]>("listKillSwitches", {
      purpose,
      query: {environment: "LOCAL"},
    });
  }
  runtimeConfiguration(purpose: string) {
    return this.api.invoke<AdminResource[]>("listRuntimeConfiguration", {
      purpose,
      query: {environment: "LOCAL"},
    });
  }
  consentPolicies(purpose: string) {
    return this.api.invoke<AdminResource[]>("listConsentPolicies", {purpose});
  }
  auditEvents(purpose: string, query: AuditQuery) {
    return this.api.listAuditEvents(purpose, query);
  }
  auditEvent(purpose: string, id: string) {
    return this.api.invoke<AuditEvent>("getAuditEvent", {purpose, path: {eventId: id}});
  }
  auditExport(purpose: string, query: Omit<AuditQuery, "limit">) {
    return this.api.exportAuditEvents(purpose, query);
  }
  releaseEvidence(purpose: string, releaseKey?: string) {
    return this.api.listReleaseEvidence(purpose, releaseKey === undefined ? {} : {releaseKey});
  }
  releaseEvidenceItem(purpose: string, id: string) {
    return this.api.getReleaseEvidence(purpose, id);
  }
  command<T = AdminResource>(operation: AdminOperationId, options: InvokeOptions) {
    return this.api.invoke<T>(operation, options);
  }
}

export function useAdminRepository(): AdminRepository {
  const {api} = useStudio();
  return useMemo(() => new AdminRepository(api), [api]);
}
