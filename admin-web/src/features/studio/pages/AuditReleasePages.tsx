import {useQuery} from "@tanstack/react-query";
import {useMemo, useState} from "react";
import {useParams} from "react-router";
import {Button, Card, Field, PageHeader, TextInput} from "../../../components/Primitives";
import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {PageState} from "../PageState";
import {useAdminRepository} from "../adminRepository";
import {useStudio} from "../StudioContext";

function initialRange() {
  const to = new Date();
  const from = new Date(to.getTime() - 7 * 86_400_000);
  return {from: from.toISOString(), to: to.toISOString()};
}

export function AuditSearchPage() {
  const repository = useAdminRepository();
  const {notify} = useStudio();
  const range = useMemo(() => initialRange(), []);
  const [purpose, setPurpose] = useState("Security and compliance audit review");
  const result = useQuery({
    queryKey: ["audit", range, purpose],
    queryFn: () => repository.auditEvents(purpose, {...range, limit: 100}),
    enabled: purpose.trim() !== "",
  });
  const exportCsv = async () => {
    const csv = await repository.auditExport(purpose, range);
    const url = URL.createObjectURL(new Blob([csv], {type: "text/csv;charset=utf-8"}));
    const anchor = document.createElement("a");
    anchor.href = url;
    anchor.download = "minduel-audit.csv";
    anchor.click();
    URL.revokeObjectURL(url);
    notify("Audit export created", "The authoritative formula-safe CSV export was downloaded.");
  };
  return (
    <>
      <PageHeader
        actions={
          <Button disabled={!result.data} onClick={() => void exportCsv()} variant="outlined">
            Export formula-safe CSV
          </Button>
        }
        description="Bounded immutable audit search. Every read and export is purpose-bound and audited."
        title="Audit search"
      />
      <Card>
        <Field label="Access purpose">
          <TextInput
            maxLength={100}
            onChange={(event) => {
              setPurpose(event.target.value);
            }}
            value={purpose}
          />
        </Field>
      </Card>
      <PageState
        empty={result.isSuccess && result.data.length === 0}
        error={result.error}
        loading={result.isLoading}
        retry={() => void result.refetch()}
      >
        <Card>
          <pre>{JSON.stringify(result.data, null, 2)}</pre>
        </Card>
      </PageState>
    </>
  );
}

export function AuditDetailPage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      description="One immutable privileged audit event from PostgreSQL."
      purpose="Audit event inspection"
      query={(purpose) => repository.auditEvent(purpose, id)}
      queryKey={["audit", id]}
      title="Audit event"
    />
  );
}
export function ReleaseGatesPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Versioned release evidence grouped by the local release candidate."
      purpose="Local release assurance"
      query={(purpose) => repository.releaseEvidence(purpose)}
      queryKey={["release", "evidence"]}
      title="Release gates"
    />
  );
}
export function ReleaseEvidencePage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      description="Append-only evidence item. Corrections create a new evidence version."
      mutation={{
        operation: "submitReleaseEvidence",
        label: "Append release evidence",
        initialBody: {
          releaseKey: "local-v1",
          evidenceType: "LOCAL_ACCEPTANCE",
          title: "",
          status: "COLLECTED",
          sourceRef: "",
          summary: "",
          changeReason: "",
        },
      }}
      purpose="Local release evidence review"
      query={(purpose) => repository.releaseEvidenceItem(purpose, id)}
      queryKey={["release", "evidence", id]}
      title="Release evidence"
    />
  );
}
