import {useParams} from "react-router";
import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {useAdminRepository} from "../adminRepository";

export function ReportQueuePage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Authoritative participant reports eligible for moderation."
      mutation={{
        operation: "openModerationCase",
        label: "Open moderation case",
        path: {resourceId: "replace-with-report-uuid"},
        initialBody: {priority: "NORMAL", changeReason: ""},
      }}
      purpose="Moderation report triage"
      query={(purpose) => repository.reports(purpose)}
      queryKey={["moderation", "reports"]}
      title="Moderation report queue"
    />
  );
}
export function ModerationCasePage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      description="Case state, evidence metadata, findings, actions, sanctions, links and appeal context."
      mutation={{
        operation: "transitionModerationCase",
        label: "Transition moderation case",
        path: {resourceId: id},
        initialBody: {
          expectedVersion: 0,
          state: "IN_REVIEW",
          priority: "NORMAL",
          assignedTo: null,
          dueAt: null,
          changeReason: "",
        },
      }}
      purpose="Moderation case investigation"
      query={(purpose) => repository.moderationCase(purpose, id)}
      queryKey={["moderation", "case", id]}
      title="Moderation case"
    />
  );
}
export function AppealQueuePage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Appeals awaiting authorised independent decision."
      mutation={{
        operation: "decideModerationAppeal",
        label: "Decide appeal",
        path: {resourceId: "replace-with-appeal-uuid"},
        initialBody: {
          expectedVersion: 0,
          decision: "UPHOLD",
          changeReason: "",
        },
      }}
      purpose="Moderation appeal review"
      query={(purpose) => repository.appeals(purpose)}
      queryKey={["moderation", "appeals"]}
      title="Appeal queue"
    />
  );
}
export function PrivacyRequestQueuePage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Verified privacy export and deletion requests with processor status."
      purpose="Privacy request processing"
      query={(purpose) => repository.privacyRequests(purpose)}
      queryKey={["privacy", "requests"]}
      title="Privacy request queue"
    />
  );
}
function PrivacyDetail({
  title,
  operation,
  body,
}: {
  readonly title: string;
  readonly operation:
    "startPrivacyRequestProcessing" | "completePrivacyRequest" | "updatePrivacyProcessorStep";
  readonly body: Record<string, unknown>;
}) {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  const path =
    operation === "updatePrivacyProcessorStep"
      ? {resourceId: id, childResourceId: "replace-with-step-uuid"}
      : {resourceId: id};
  return (
    <AuthoritativeResourcePage
      description="Authoritative privacy workflow state and processor evidence."
      mutation={{operation, label: title, path, initialBody: body}}
      purpose="Privacy rights request fulfilment"
      query={(purpose) => repository.privacyRequest(purpose, id)}
      queryKey={["privacy", "request", id]}
      title={title}
    />
  );
}
export function ExportRequestPage() {
  return (
    <PrivacyDetail
      body={{expectedVersion: 0, changeReason: ""}}
      operation="startPrivacyRequestProcessing"
      title="Export request"
    />
  );
}
export function DeletionRequestPage() {
  return (
    <PrivacyDetail
      body={{
        expectedVersion: 0,
        exportObjectKey: null,
        expiresAt: null,
        retainedScope: [],
        changeReason: "",
      }}
      operation="completePrivacyRequest"
      title="Deletion request"
    />
  );
}
export function ProcessorOperationPage() {
  return (
    <PrivacyDetail
      body={{expectedVersion: 0, status: "COMPLETED", evidenceRef: "", changeReason: ""}}
      operation="updatePrivacyProcessorStep"
      title="Processor operation"
    />
  );
}
export function LegalHoldPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Active and released legal holds governing privacy retention."
      mutation={{
        operation: "createPrivacyLegalHold",
        label: "Create legal hold",
        initialBody: {
          scope: [],
          authorityRef: "",
          startsAt: null,
          expiresAt: "",
          nextReviewAt: "",
          changeReason: "",
        },
      }}
      purpose="Legal hold administration"
      query={(purpose) => repository.legalHolds(purpose)}
      queryKey={["privacy", "holds"]}
      title="Legal holds"
    />
  );
}
