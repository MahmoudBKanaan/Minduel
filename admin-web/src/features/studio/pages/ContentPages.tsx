import {textValue} from "../resourceModel";
import {Link, useNavigate, useParams} from "react-router";
import {AuthoritativeResourcePage, type MutationDefinition} from "../AuthoritativeResourcePage";
import {useAdminRepository} from "../adminRepository";
import {contentKind, record, type RecordData} from "../resourceModel";
import {ContentComparison} from "../ContentComparison";

const zeros = Array.from({length: 32}, () => 0);
const reason = {expectedVersion: 0, changeReason: ""};
const contentPath = (row: RecordData) => ({kind: contentKind(row), resourceId: textValue(row.id)});
export function lifecycleActions(kind?: string, id?: string): MutationDefinition[] {
  const path = kind && id ? {kind, resourceId: id} : contentPath;
  return (
    [
      ["submitContentForReview", "Submit for review", ["DRAFT"]],
      ["approveContentVersion", "Approve content version", ["IN_REVIEW"]],
      ["activateContentVersion", "Activate content", ["APPROVED", "SUSPENDED"]],
      ["suspendContentVersion", "Suspend content", ["ACTIVE"]],
      [
        "retireContentVersion",
        "Retire content",
        ["DRAFT", "IN_REVIEW", "APPROVED", "ACTIVE", "SUSPENDED"],
      ],
    ] as const
  ).map(([operation, label, states]) => ({
    operation,
    label,
    path,
    selection: true,
    prefill: false,
    initialBody: reason,
    available: (row) => (states as readonly string[]).includes(textValue(row.lifecycle)),
  }));
}
export function CompetitionListPage() {
  const repository = useAdminRepository();
  const navigate = useNavigate();
  return (
    <AuthoritativeResourcePage
      area="content"
      title="Competitions"
      description="Manage competition titles, languages, safety classifications and publication."
      purpose="Competition content administration"
      query={(purpose) => repository.competitionVersions(purpose)}
      queryKey={["content", "competitions"]}
      headerMutation={{
        operation: "createCompetitionDraft",
        label: "Create competition draft",
        prefill: false,
        initialBody: {
          stableKey: "",
          language: "en",
          difficulty: "STANDARD",
          durationMinutes: 10,
          safetyClass: "GENERAL",
          localization: {title: "", description: "", examples: [], warnings: []},
          vector: zeros,
          algorithmVersion: "v1",
        },
      }}
      onSaved={(value) => {
        const result = record(value);
        if (result.id && result.lifecycle === "DRAFT")
          navigate(`/content/competitions/${textValue(result.id)}`);
      }}
    />
  );
}
export function QuestionListPage() {
  const repository = useAdminRepository();
  const navigate = useNavigate();
  return (
    <AuthoritativeResourcePage
      area="content"
      title="Questions"
      description="Create and review question wording, scoring guidance, affinity and source licences."
      purpose="Question content administration"
      query={(purpose) => repository.command("listQuestionVersions", {purpose})}
      queryKey={["content", "questions"]}
      mutations={[
        {
          operation: "createQuestionDraft",
          label: "Create question draft",
          prefill: false,
          initialBody: {
            stableKey: "",
            language: "en",
            difficulty: "STANDARD",
            safetyClass: "GENERAL",
            scoringGuidance: "",
            sourceRef: "",
            licenceRef: "",
            localization: {wording: "", explanation: "", tags: []},
            affinityTarget: zeros,
            neutralTarget: true,
            algorithmVersion: "v1",
          },
        },
        ...lifecycleActions(),
      ]}
      onSaved={(value) => {
        const result = record(value);
        if (result.id && result.lifecycle === "DRAFT")
          navigate(`/content/questions/${textValue(result.id)}`);
      }}
    />
  );
}
export function CompetitionEditorPage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      title="Competition editor"
      description="Edit draft content, review the affinity profile, and manage publication."
      purpose="Competition version editing"
      query={(purpose) => repository.contentVersion(purpose, "COMPETITION", id)}
      queryKey={["content", "competition", id]}
      mutations={[
        {
          operation: "updateCompetitionLocalization",
          label: "Update competition localisation",
          path: {resourceId: id},
          selection: true,
          available: (row) => !row.lifecycle || row.lifecycle === "DRAFT",
          initialBody: {
            ...reason,
            localization: {title: "", description: "", examples: [], warnings: []},
          },
        },
        {
          operation: "updateCompetitionVector",
          label: "Update affinity preferences",
          path: {resourceId: id},
          selection: true,
          available: (row) => row.lifecycle === "DRAFT",
          initialBody: {...reason, values: zeros, algorithmVersion: "v1"},
        },
        ...lifecycleActions("COMPETITION", id),
      ]}
    >
      <Link to="/content/competitions">Back to competitions</Link>
      <ContentComparison kind="COMPETITION" id={id} />
    </AuthoritativeResourcePage>
  );
}
export function QuestionEditorPage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  const editable = (row: RecordData) => row.lifecycle === "DRAFT";
  return (
    <AuthoritativeResourcePage
      title="Question editor"
      description="Review question wording, guidance, safety, affinity and source licences."
      purpose="Question version editing"
      query={(purpose) => repository.contentVersion(purpose, "QUESTION", id)}
      queryKey={["content", "question", id]}
      mutations={[
        {
          operation: "updateQuestionLocalization",
          label: "Update question localisation",
          path: {resourceId: id},
          selection: true,
          available: editable,
          initialBody: {...reason, localization: {wording: "", explanation: "", tags: []}},
        },
        {
          operation: "updateQuestionAffinityTarget",
          label: "Update affinity preferences",
          path: {resourceId: id},
          selection: true,
          available: editable,
          initialBody: {...reason, values: zeros, neutral: false, algorithmVersion: "v1"},
        },
        {
          operation: "updateQuestionSourceAndLicense",
          label: "Update source and licence",
          path: {resourceId: id},
          selection: true,
          available: editable,
          initialBody: {...reason, sourceRef: "", licenceRef: ""},
        },
        ...lifecycleActions("QUESTION", id),
      ]}
    >
      <Link to="/content/questions">Back to questions</Link>
      <ContentComparison kind="QUESTION" id={id} />
    </AuthoritativeResourcePage>
  );
}
export function AssessmentPackPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="assessment"
      title="Assessment packs"
      description="Review each language's assessment version, item count, approval and publication status."
      purpose="Assessment content review"
      query={(purpose) => repository.assessmentPacks(purpose)}
      queryKey={["content", "assessment-packs"]}
    />
  );
}
export function ContentReviewPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="content"
      title="Content review queue"
      description="Inspect submitted competitions and questions before independent approval. Authors cannot approve their own content."
      purpose="Independent content review"
      query={(purpose) => repository.reviewQueue(purpose)}
      queryKey={["content", "review"]}
      mutations={lifecycleActions()}
    />
  );
}
