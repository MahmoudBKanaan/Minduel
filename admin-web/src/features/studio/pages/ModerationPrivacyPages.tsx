import {textValue} from "../resourceModel";
import {Link, useNavigate, useParams} from "react-router";
import {AuthoritativeResourcePage, type MutationDefinition} from "../AuthoritativeResourcePage";
import {useAdminRepository} from "../adminRepository";
import {record} from "../resourceModel";
const reason = {expectedVersion: 0, changeReason: ""};
export function ReportQueuePage() {
  const repository = useAdminRepository();
  const navigate = useNavigate();
  return (
    <AuthoritativeResourcePage
      area="reports"
      title="Moderation report queue"
      description="Triage participant reports and open the linked investigation."
      purpose="Moderation report triage"
      query={(purpose) => repository.reports(purpose)}
      queryKey={["moderation", "reports"]}
      mutations={[
        {
          operation: "openModerationCase",
          label: "Open moderation case",
          selection: true,
          available: (row) => !row.caseId,
          path: (row) => ({resourceId: textValue(row.id)}),
          prefill: false,
          initialBody: {priority: "MEDIUM", changeReason: ""},
        },
      ]}
      onSaved={(value) => {
        const result = record(value);
        if (result.id) navigate(`/moderation/reports/${textValue(result.id)}`);
      }}
    />
  );
}
export function ModerationCasePage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  const action = (
    operation: MutationDefinition["operation"],
    label: string,
    body: Record<string, unknown>,
    prefill = false,
  ): MutationDefinition => ({
    operation,
    label,
    selection: true,
    path: {resourceId: id},
    prefill,
    initialBody: {...reason, ...body},
  });
  return (
    <AuthoritativeResourcePage
      title="Moderation case"
      description="Investigate report context, record findings, manage actions and review related cases."
      purpose="Moderation case investigation"
      query={(purpose) => repository.moderationCase(purpose, id)}
      queryKey={["moderation", "case", id]}
      mutations={[
        action(
          "transitionModerationCase",
          "Update case",
          {state: "IN_REVIEW", priority: "MEDIUM", assignedTo: null, dueAt: null},
          true,
        ),
        action("addModerationEvidenceMetadata", "Add evidence reference", {
          evidenceType: "REPORT_METADATA",
          sourceObjectType: "REPORT",
          sourceObjectId: null,
          metadata: {description: ""},
        }),
        action("addModerationFinding", "Record finding", {
          findingCode: "",
          determination: "INCONCLUSIVE",
          summary: "",
        }),
        action("createModerationAction", "Record moderation action", {
          actionType: "WARNING",
          reasonCode: "",
          startsAt: null,
          endsAt: null,
        }),
        action("issueModerationSanction", "Issue sanction", {
          actionType: "SUSPENSION",
          reasonCode: "",
          startsAt: null,
          endsAt: null,
        }),
        action("linkModerationCase", "Link related case", {linkedCaseId: "", relation: "RELATED"}),
      ]}
    >
      <Link to="/moderation/reports">Back to reports</Link>
    </AuthoritativeResourcePage>
  );
}
export function AppealQueuePage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="appeals"
      title="Appeal queue"
      description="Review appeals and record an independent decision."
      purpose="Moderation appeal review"
      query={(purpose) => repository.appeals(purpose)}
      queryKey={["moderation", "appeals"]}
      mutations={[
        {
          operation: "decideModerationAppeal",
          label: "Decide appeal",
          selection: true,
          available: (row) => !row.decidedAt,
          path: (row) => ({resourceId: textValue(row.id)}),
          prefill: false,
          initialBody: {...reason, decision: "UPHOLD"},
        },
      ]}
    />
  );
}
export function PrivacyRequestQueuePage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="privacy"
      title="Privacy request queue"
      description="Track export and deletion requests, identity verification, deadlines and processor progress."
      purpose="Privacy request processing"
      query={(purpose) => repository.privacyRequests(purpose)}
      queryKey={["privacy", "requests"]}
    />
  );
}
function PrivacyDetail({title}: {readonly title: string}) {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  const action = (
    operation: MutationDefinition["operation"],
    label: string,
    body = {},
    childCollection?: string,
  ): MutationDefinition => ({
    operation,
    label,
    selection: true,
    path: {resourceId: id},
    prefill: false,
    initialBody: {...reason, ...body},
    ...(childCollection ? {childCollection} : {}),
    available: (row) => {
      if (["READY", "COMPLETED"].includes(textValue(row.status))) return false;
      if (operation === "startPrivacyRequestProcessing")
        return (
          row.identityVerificationStatus === "VERIFIED" &&
          ["REQUESTED", "RESTRICTED"].includes(textValue(row.status))
        );
      if (operation === "completePrivacyRequest")
        return row.status === "PROCESSING" && row.identityVerificationStatus === "VERIFIED";
      return true;
    },
    ...(childCollection
      ? {
          childAvailable: (row: Record<string, unknown>) =>
            childCollection === "exceptions"
              ? row.status === "OPEN"
              : !["COMPLETED", "FAILED"].includes(textValue(row.status)),
        }
      : {}),
  });
  return (
    <AuthoritativeResourcePage
      title={title}
      description="Verify identity, fulfil the request, and track processor evidence and retained data."
      purpose="Privacy rights request fulfilment"
      query={(purpose) => repository.privacyRequest(purpose, id)}
      queryKey={["privacy", "request", id]}
      mutations={[
        action("updatePrivacyIdentityVerification", "Update identity verification", {
          status: "VERIFIED",
          method: "",
        }),
        action("startPrivacyRequestProcessing", "Start processing"),
        action("createPrivacyProcessorStep", "Add processor step", {
          processorKey: "",
          operation: "CONFIRM",
        }),
        action(
          "updatePrivacyProcessorStep",
          "Update processor step",
          {status: "COMPLETED", evidenceRef: ""},
          "processorSteps",
        ),
        action("createPrivacyRequestException", "Record exception", {
          type: "MANUAL_REVIEW",
          reason: "",
        }),
        action(
          "resolvePrivacyRequestException",
          "Resolve exception",
          {resolution: ""},
          "exceptions",
        ),
        action("completePrivacyRequest", "Complete request", {
          exportObjectKey: null,
          expiresAt: null,
          retainedScope: [],
        }),
      ]}
    >
      <div className="resource-actions">
        <Link to="/privacy/requests">Back to privacy requests</Link>
        <Link to={`/privacy/processors/${id}`}>Processor operations</Link>
      </div>
    </AuthoritativeResourcePage>
  );
}
export function ExportRequestPage() {
  return <PrivacyDetail title="Export request" />;
}
export function DeletionRequestPage() {
  return <PrivacyDetail title="Deletion request" />;
}
export function ProcessorOperationPage() {
  return <PrivacyDetail title="Processor operation" />;
}
export function LegalHoldPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="holds"
      title="Legal holds"
      description="Manage the authority, scope, expiry and review dates for retained data."
      purpose="Legal hold administration"
      query={(purpose) => repository.legalHolds(purpose)}
      queryKey={["privacy", "holds"]}
      mutations={[
        {
          operation: "createPrivacyLegalHold",
          label: "Create legal hold",
          prefill: false,
          initialBody: {
            scope: [],
            authorityRef: "",
            startsAt: null,
            expiresAt: "",
            nextReviewAt: "",
            changeReason: "",
          },
        },
        {
          operation: "reviewPrivacyLegalHold",
          label: "Review legal hold",
          selection: true,
          available: (row) => row.status === "ACTIVE",
          path: (row) => ({resourceId: textValue(row.id)}),
          initialBody: {...reason, nextReviewAt: ""},
        },
        {
          operation: "releasePrivacyLegalHold",
          label: "Release legal hold",
          selection: true,
          available: (row) => row.status === "ACTIVE",
          path: (row) => ({resourceId: textValue(row.id)}),
          initialBody: reason,
        },
      ]}
    />
  );
}
