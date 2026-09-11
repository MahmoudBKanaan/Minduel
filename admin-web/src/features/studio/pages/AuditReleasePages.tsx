import {localDateTime} from "../resourceModel";
import {useMutation, useQuery} from "@tanstack/react-query";
import {useState} from "react";
import {Link, useParams} from "react-router";
import {
  Badge,
  Button,
  Card,
  DataTable,
  Field,
  PageHeader,
  TextInput,
} from "../../../components/Primitives";
import releaseGates from "../../../generated/release-gates.json";
import {humanize} from "../resourceModel";
import type {AuditQuery} from "../../../api/admin-generated";
import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {PageState} from "../PageState";
import {ResourceData} from "../ResourceData";
import {useAdminRepository} from "../adminRepository";
import {useStudio} from "../StudioContext";

function initialRange(): AuditQuery {
  const now = new Date();
  return {
    from: new Date(now.getTime() - 7 * 86_400_000).toISOString(),
    to: now.toISOString(),
    limit: 100,
  };
}
export function AuditSearchPage() {
  const repository = useAdminRepository();
  const {notify} = useStudio();
  const [filters, setFilters] = useState<AuditQuery>(initialRange);
  const [applied, setApplied] = useState(filters);
  const [purpose, setPurpose] = useState("Security and compliance audit review");
  const [appliedPurpose, setAppliedPurpose] = useState(purpose);
  const result = useQuery({
    queryKey: ["audit", applied, appliedPurpose],
    queryFn: () => repository.auditEvents(appliedPurpose, applied),
  });
  const exportCsv = useMutation({
    mutationFn: async () => {
      const csv = await repository.auditExport(appliedPurpose, applied);
      const url = URL.createObjectURL(new Blob([csv], {type: "text/csv;charset=utf-8"}));
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = "minduel-audit.csv";
      document.body.append(anchor);
      anchor.click();
      anchor.remove();
      setTimeout(() => {
        URL.revokeObjectURL(url);
      }, 1000);
    },
    onSuccess: () => {
      notify("Audit export downloaded", "The exported records use the current search filters.");
    },
  });
  return (
    <>
      <PageHeader
        title="Audit search"
        description="Search privileged access and changes by date, actor, object and outcome."
        actions={
          <Button
            disabled={!result.data || exportCsv.isPending}
            onClick={() => {
              exportCsv.mutate();
            }}
            variant="outlined"
          >
            {exportCsv.isPending ? "Exporting…" : "Export CSV"}
          </Button>
        }
      />
      <Card>
        <form
          onSubmit={(event) => {
            event.preventDefault();
            setApplied(filters);
            setAppliedPurpose(purpose.trim());
          }}
        >
          <div className="form-grid form-grid--two">
            <Field label="From">
              <TextInput
                required
                type="datetime-local"
                value={localDateTime(filters.from)}
                onChange={(event) => {
                  setFilters({
                    ...filters,
                    from: event.target.value ? new Date(event.target.value).toISOString() : "",
                  });
                }}
              />
            </Field>
            <Field label="To">
              <TextInput
                required
                type="datetime-local"
                value={localDateTime(filters.to)}
                onChange={(event) => {
                  setFilters({
                    ...filters,
                    to: event.target.value ? new Date(event.target.value).toISOString() : "",
                  });
                }}
              />
            </Field>
            {(
              ["actorId", "action", "objectType", "objectId", "outcome", "correlationId"] as const
            ).map((key) => (
              <Field
                key={key}
                label={
                  {
                    actorId: "Actor ID",
                    action: "Action",
                    objectType: "Object type",
                    objectId: "Object ID",
                    outcome: "Outcome",
                    correlationId: "Correlation ID",
                  }[key]
                }
              >
                <TextInput
                  value={filters[key] ?? ""}
                  onChange={(event) => {
                    setFilters({...filters, [key]: event.target.value || undefined});
                  }}
                />
              </Field>
            ))}
            <Field label="Access purpose">
              <TextInput
                required
                maxLength={100}
                value={purpose}
                onChange={(event) => {
                  setPurpose(event.target.value);
                }}
              />
            </Field>
          </div>
          <Button type="submit" disabled={Date.parse(filters.from) > Date.parse(filters.to)}>
            Search audit history
          </Button>
        </form>
      </Card>
      {exportCsv.error && <PageState error={exportCsv.error} />}
      <PageState
        loading={result.isLoading}
        error={result.error}
        empty={result.isSuccess && result.data.length === 0}
        retry={() => void result.refetch()}
      >
        <Card>
          <ResourceData data={result.data} area="audit" />
        </Card>
      </PageState>
      <p>
        Showing up to 100 records. Narrow the date range or export the filtered results for further
        review.
      </p>
    </>
  );
}
export function AuditDetailPage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      title="Audit event"
      description="Review the actor, purpose, outcome and change history for this immutable event."
      purpose="Audit event inspection"
      query={(purpose) => repository.auditEvent(purpose, id)}
      queryKey={["audit", id]}
    >
      <Link to="/audit">Back to audit search</Link>
    </AuthoritativeResourcePage>
  );
}
export function ReleaseGatesPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="release"
      title="Release gates"
      description="Review collected release evidence. Evidence status alone does not approve a commercial release."
      purpose="Local release assurance"
      query={(purpose) => repository.releaseEvidence(purpose)}
      queryKey={["release", "evidence"]}
    >
      <Card>
        <h2>
          Commercial approval{" "}
          <Badge tone={releaseGates.status === "READY" ? "positive" : "warning"}>
            {humanize(releaseGates.status)}
          </Badge>
        </h2>
        <p>
          These requirements and approval records come from the controlled release manifest at build
          time. The live evidence register below is separate; uploading evidence does not approve a
          gate.
        </p>
        <Link to="/release/evidence/new">Add release evidence</Link>
        <DataTable
          caption="Controlled commercial release gates"
          rows={releaseGates.gates}
          rowKey={(gate) => gate.id}
          columns={[
            {key: "gate", header: "Gate", cell: (gate) => humanize(gate.id)},
            {
              key: "requirement",
              header: "Required evidence",
              cell: (gate) => gate.requiredEvidence,
            },
            {
              key: "evidence",
              header: "Evidence references",
              cell: (gate) => gate.evidencePaths.length || "None recorded",
            },
            {
              key: "approval",
              header: "Approvers",
              cell: (gate) => gate.approverIdentities.length || "None recorded",
            },
          ]}
        />
      </Card>
    </AuthoritativeResourcePage>
  );
}
export function ReleaseEvidencePage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      title="Release evidence"
      description="Review an evidence item or append a new record. Existing evidence is preserved."
      purpose="Local release evidence review"
      query={(purpose) =>
        id === "new" ? Promise.resolve({}) : repository.releaseEvidenceItem(purpose, id)
      }
      queryKey={["release", "evidence", id]}
      mutations={[
        {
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
        },
      ]}
    >
      <Link to="/release/gates">Back to release evidence register</Link>
    </AuthoritativeResourcePage>
  );
}
