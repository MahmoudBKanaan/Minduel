import {useParams} from "react-router";
import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {useAdminRepository} from "../adminRepository";

const zeros = Array.from({length: 32}, () => 0);

export function CompetitionListPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Versioned competition content stored in PostgreSQL."
      mutation={{
        operation: "createCompetitionDraft",
        label: "Create competition draft",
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
      purpose="Competition content administration"
      query={(purpose) => repository.competitionVersions(purpose)}
      queryKey={["content", "competitions"]}
      title="Competitions"
    />
  );
}

export function CompetitionEditorPage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      description="Authoritative competition version, localisation and affinity vector."
      mutation={{
        operation: "updateCompetitionLocalization",
        label: "Update competition localisation",
        path: {resourceId: id},
        initialBody: {
          expectedVersion: 0,
          localization: {title: "", description: "", examples: [], warnings: []},
          changeReason: "",
        },
      }}
      purpose="Competition version editing"
      query={(purpose) => repository.contentVersion(purpose, "COMPETITION", id)}
      queryKey={["content", "competition", id]}
      title="Competition editor"
    />
  );
}

export function QuestionEditorPage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      description="Authoritative question wording, safety, target and source/licence state."
      mutation={{
        operation: "updateQuestionLocalization",
        label: "Update question localisation",
        path: {resourceId: id},
        initialBody: {
          expectedVersion: 0,
          localization: {wording: "", explanation: "", tags: []},
          changeReason: "",
        },
      }}
      purpose="Question version editing"
      query={(purpose) => repository.contentVersion(purpose, "QUESTION", id)}
      queryKey={["content", "question", id]}
      title="Question editor"
    />
  );
}

export function AssessmentPackPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Language-scoped assessment packs and their reviewed lifecycle state."
      purpose="Assessment content review"
      query={(purpose) => repository.assessmentPacks(purpose)}
      queryKey={["content", "assessment-packs"]}
      title="Assessment packs"
    />
  );
}

export function ContentReviewPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Competition and question versions awaiting independent review."
      mutation={{
        operation: "approveContentVersion",
        label: "Approve content version",
        path: {kind: "COMPETITION", resourceId: "replace-with-version-uuid"},
        initialBody: {expectedVersion: 0, changeReason: ""},
      }}
      purpose="Independent content review"
      query={(purpose) => repository.reviewQueue(purpose)}
      queryKey={["content", "review"]}
      title="Content review queue"
    />
  );
}
