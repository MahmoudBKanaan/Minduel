import {useMemo, useState} from "react";
import {useNavigate, useParams} from "react-router";
import {
  Badge,
  Banner,
  Button,
  Card,
  CardHeader,
  DataTable,
  type Column,
  DetailList,
  Dialog,
  Field,
  PageHeader,
  SearchField,
  Select,
  SideSheet,
  StatCard,
  StatusBadge,
  Tabs,
  TextArea,
  TextInput,
  Timeline,
} from "../../../components/Primitives";
import {auditEvents, releaseGates} from "../data";
import {PageState} from "../PageState";
import {useStudio} from "../StudioContext";

export function AuditSearchPage() {
  const navigate = useNavigate();
  const {notify, t} = useStudio();
  const [purpose, setPurpose] = useState("");
  const [searched, setSearched] = useState(false);
  const [query, setQuery] = useState("");
  const rows = useMemo(
    () =>
      auditEvents.filter((row) =>
        `${row.actor} ${row.action} ${row.object} ${row.correlation}`
          .toLowerCase()
          .includes(query.toLowerCase()),
      ),
    [query],
  );
  type AuditEvent = (typeof auditEvents)[number];
  const columns: readonly Column<AuditEvent>[] = [
    {key: "time", header: "Timestamp (UTC)", cell: (row) => <time>{row.time}</time>},
    {key: "actor", header: "Actor", cell: (row) => <strong>{row.actor}</strong>},
    {key: "role", header: "Role", cell: (row) => row.role},
    {key: "action", header: "Action", cell: (row) => <code>{row.action}</code>},
    {key: "object", header: "Object", cell: (row) => row.object},
    {key: "purpose", header: "Purpose", cell: (row) => row.purpose},
    {
      key: "outcome",
      header: "Outcome",
      cell: (row) => <StatusBadge tone="positive">{row.outcome}</StatusBadge>,
    },
    {
      key: "environment",
      header: "Environment",
      cell: (row) => (
        <Badge tone={row.environment === "PRODUCTION" ? "warning" : "info"}>
          {row.environment}
        </Badge>
      ),
    },
    {key: "correlation", header: "Correlation", cell: (row) => <code>{row.correlation}</code>},
  ];
  const runSearch = () => {
    if (purpose === "") {
      notify(
        "Purpose required",
        "Select an approved audit-access purpose before searching.",
        "warning",
      );
      return;
    }
    setSearched(true);
    notify(
      "Audit read recorded",
      `Purpose “${purpose}” was attached to this restricted search.`,
      "info",
    );
  };
  return (
    <PageState>
      <PageHeader
        actions={
          <Button
            disabled={!searched}
            onClick={() => {
              notify(
                "Signed report created",
                "Formula-safe CSV fields and a signed manifest were generated.",
                "positive",
              );
            }}
            variant="outlined"
          >
            Export signed report
          </Button>
        }
        description="Search is explicit and purpose-bound. Restricted audit reads are themselves immutably audited."
        meta={<Badge>Source time: UTC · Display: AST (UTC+03:00)</Badge>}
        title={t("page.auditSearch")}
      />
      <Banner title="Sensitive Data Notice" tone="warning">
        Audit evidence may reveal privileged activity. Use only for an approved purpose and avoid
        unnecessary personal data.
      </Banner>
      <Card className="audit-search-panel">
        <div className="form-grid form-grid--four">
          <Field label="Access purpose">
            <Select
              value={purpose}
              onChange={(event) => {
                setPurpose(event.target.value);
              }}
            >
              <option value="">Choose purpose</option>
              <option>Security investigation</option>
              <option>Privacy rights request</option>
              <option>Release assurance</option>
              <option>Access review</option>
            </Select>
          </Field>
          <Field label="Actor">
            <TextInput placeholder="Exact staff identity" />
          </Field>
          <Field label="Role">
            <Select defaultValue="All authorised roles">
              <option>All authorised roles</option>
              <option>System Administrator</option>
              <option>Privacy Operator</option>
              <option>Moderator</option>
            </Select>
          </Field>
          <Field label="Action">
            <TextInput placeholder="FEATURE_FLAG_UPDATED" />
          </Field>
          <Field label="Object type">
            <Select defaultValue="All object types">
              <option>All object types</option>
              <option>Configuration</option>
              <option>Privacy request</option>
              <option>Moderation case</option>
              <option>Content version</option>
            </Select>
          </Field>
          <Field label="Object ID">
            <TextInput placeholder="Exact ID" />
          </Field>
          <Field label="Outcome">
            <Select defaultValue="All outcomes">
              <option>All outcomes</option>
              <option>Success</option>
              <option>Denied</option>
              <option>Failed</option>
            </Select>
          </Field>
          <Field label="Environment">
            <Select defaultValue="All environments">
              <option>All environments</option>
              <option>PRODUCTION</option>
              <option>STAGING</option>
            </Select>
          </Field>
          <Field label="Correlation ID">
            <TextInput placeholder="cor-…" />
          </Field>
          <Field label="From">
            <TextInput type="datetime-local" />
          </Field>
          <Field label="To">
            <TextInput type="datetime-local" />
          </Field>
        </div>
        <div className="audit-search-actions">
          <SearchField
            onChange={(event) => {
              setQuery(event.target.value);
            }}
            placeholder="Filter returned rows"
            value={query}
          />
          <Button icon="search" onClick={runSearch}>
            Run audited search
          </Button>
          <Button variant="text">Save personal filter</Button>
        </div>
      </Card>
      {searched ? (
        <Card>
          <DataTable
            columns={columns}
            onRowClick={(row) => navigate(`/audit/${row.id}`)}
            rowKey={(row) => row.id}
            rows={rows}
          />
        </Card>
      ) : (
        <Card>
          <div className="empty-state compact-empty">
            <h2>No broad default event stream</h2>
            <p>Select a purpose and explicit criteria to access permitted audit evidence.</p>
          </div>
        </Card>
      )}
    </PageState>
  );
}

export function AuditDetailPage() {
  const {id = "AUD-01J3D9X8"} = useParams();
  const navigate = useNavigate();
  const {notify, t} = useStudio();
  const event = auditEvents.find((row) => row.id === id) ?? auditEvents[0];
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button onClick={() => navigate("/configuration/feature-flags")} variant="outlined">
              Open related object
            </Button>
            <Button onClick={() => navigate("/release/evidence/RC-2026.07.22")} variant="outlined">
              Open release evidence
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Signed audit record exported",
                  `${event.id} was exported with integrity metadata.`,
                  "positive",
                );
              }}
            >
              Export signed record
            </Button>
          </>
        }
        description="Immutable privileged event with redacted before/after summaries and verifiable chain references."
        meta={
          <>
            <Badge>{event.id}</Badge>
            <StatusBadge tone="positive">Integrity verified</StatusBadge>
            <Badge>Retention: Security audit · 7 years</Badge>
          </>
        }
        title={t("page.auditDetail")}
      />
      <div className="dashboard-grid dashboard-grid--two">
        <Card>
          <CardHeader title="Actor and action" />
          <DetailList
            items={[
              {label: "Actor", value: event.actor},
              {label: "Role", value: event.role},
              {label: "Admin session", value: <code>ADM-SES-7D2A</code>},
              {label: "Device reference", value: "Managed workstation · compliant"},
              {label: "Purpose", value: event.purpose},
              {label: "Action", value: <code>{event.action}</code>},
              {label: "Object type", value: "Feature flag"},
              {label: "Object ID", value: <code>{event.object}</code>},
              {label: "Environment", value: <Badge tone="info">{event.environment}</Badge>},
              {label: "Correlation ID", value: <code>{event.correlation}</code>},
              {label: "Timestamp", value: event.time},
            ]}
          />
        </Card>
        <Card>
          <CardHeader title="Control evidence" />
          <DetailList
            items={[
              {label: "Outcome", value: <StatusBadge tone="positive">Success</StatusBadge>},
              {
                label: "Step-up result",
                value: <StatusBadge tone="positive">Passkey verified</StatusBadge>,
              },
              {label: "Approval chain", value: "System Administrator → Security approver"},
              {label: "Policy version", value: <code>ADMIN-POLICY-2026.3</code>},
              {label: "Configuration version", value: "v18 → v19"},
              {label: "Evidence reference", value: <code>EVID-RC-2026-07-22-044</code>},
              {label: "Immutable", value: <Badge tone="positive">Append-only</Badge>},
            ]}
          />
        </Card>
      </div>
      <Card>
        <CardHeader
          subtitle="Values are structured text, never rendered as raw HTML."
          title="Redacted before / after summary"
        />
        <div className="before-after">
          <div>
            <span>Before</span>
            <pre>{`enabled: false\nrollout: 0%\nupdatedBy: [redacted by policy]`}</pre>
          </div>
          <div>
            <span>After</span>
            <pre>{`enabled: true\nrollout: 100%\nupdatedBy: [redacted by policy]`}</pre>
          </div>
        </div>
        <div className="redaction-legend">
          <Badge>Field unavailable</Badge>
          <span>Source field not present</span>
          <Badge>Redacted by policy</Badge>
          <span>Stored but hidden for this purpose</span>
          <Badge>Not collected</Badge>
          <span>System never collected it</span>
        </div>
      </Card>
      <Card>
        <CardHeader title="Integrity chain" />
        <Timeline
          items={[
            {
              title: "Predecessor verified",
              time: "hash 91bf…20a4",
              detail: "AUD-01J3D7V2 · signature valid",
              tone: "positive",
            },
            {
              title: "Current event manifest",
              time: "hash 144c…c821",
              detail: "Canonical record and evidence references verified",
              tone: "positive",
            },
            {
              title: "Evidence pack anchor",
              time: "manifest 830d…e5a1",
              detail: "Release candidate RC-2026.07.22",
              tone: "info",
            },
          ]}
        />
        <Banner title="Cryptographic secrets are not exposed" tone="neutral">
          The portal shows verification outcomes and references only, never private signing keys or
          raw secret material.
        </Banner>
      </Card>
    </PageState>
  );
}

export function ReleaseGatesPage() {
  const {notify, t} = useStudio();
  const [selected, setSelected] = useState<(typeof releaseGates)[number]>(releaseGates[0]);
  const [sheetOpen, setSheetOpen] = useState(false);
  const [approveOpen, setApproveOpen] = useState(false);
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify(
                  "Evidence reference added",
                  "The reference is pending owner validation.",
                  "info",
                );
              }}
              variant="outlined"
            >
              Add evidence reference
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Gate reviews requested",
                  "Owners were notified of unresolved evidence and blockers.",
                  "warning",
                );
              }}
            >
              Request review
            </Button>
          </>
        }
        description="Commercial readiness is an evidence-and-approval decision, not a percentage. Documentation completion alone is not proof."
        meta={
          <>
            <Badge>RC-2026.07.22</Badge>
            <Badge>commit a19f7e4</Badge>
            <Badge>digest sha256:7c2a…</Badge>
            <StatusBadge tone="critical">Not ready</StatusBadge>
          </>
        }
        title={t("page.releaseGates")}
      />
      <div className="stat-grid stat-grid--four">
        <StatCard detail="Specification" label="Passed" tone="positive" value="1" />
        <StatCard detail="Evidence under review" label="In review" tone="warning" value="5" />
        <StatCard
          detail="Assessment, privacy, localisation"
          label="Blocked"
          tone="critical"
          value="3"
        />
        <StatCard detail="Awaiting evidence" label="Pending" value="3" />
      </div>
      <Banner title="Public launch prohibited" tone="critical">
        Every applicable gate requires objective evidence and accountable approvals from Product,
        Engineering, Security, Privacy/Legal, Trust & Safety and Operations.
      </Banner>
      <div className="gate-grid">
        {releaseGates.map((gate) => (
          <Card className={`gate-card gate-card--${gate.tone}`} key={gate.name}>
            <div className="gate-card__top">
              <StatusBadge tone={gate.tone}>{gate.status}</StatusBadge>
              <span>{gate.evidence} evidence</span>
            </div>
            <h2>{gate.name}</h2>
            <DetailList
              items={[
                {label: "Owner", value: gate.owner},
                {label: "Blockers", value: gate.blockers},
                {label: "Last review", value: gate.review},
                {label: "Approvers", value: `${gate.approvers} recorded`},
              ]}
            />
            <Button
              onClick={() => {
                setSelected(gate);
                setSheetOpen(true);
              }}
              variant="text"
            >
              Review gate
            </Button>
          </Card>
        ))}
      </div>
      <SideSheet
        onClose={() => {
          setSheetOpen(false);
        }}
        open={sheetOpen}
        subtitle={`${selected.owner} · ${selected.status}`}
        title={selected.name}
      >
        <DetailList
          items={[
            {label: "Required evidence", value: selected.evidence.split(" / ")[1]},
            {label: "Completed evidence", value: selected.evidence.split(" / ")[0]},
            {label: "Open blockers", value: selected.blockers},
            {label: "Last review", value: selected.review},
            {label: "Approvers", value: selected.approvers},
          ]}
        />
        <h3>Exact gate requirements</h3>
        <ul className="checklist">
          <li className="done">Requirement traceability paths exist</li>
          <li className="done">Evidence items include owner, time, environment and outcome</li>
          <li>Independent review complete</li>
          <li>Unresolved risks explicitly accepted or closed</li>
          <li>Release artefact digest matches evidence</li>
        </ul>
        <h3>Unresolved risks</h3>
        <Banner title="Evidence gap" tone={selected.blockers > 0 ? "critical" : "warning"}>
          {selected.blockers > 0
            ? `${selected.blockers} blocking issue(s) require accountable closure.`
            : "Review and final approval are still pending."}
        </Banner>
        <div className="button-grid">
          <Button
            onClick={() => {
              notify("Review requested", `${selected.name} owner was notified.`, "info");
            }}
            variant="outlined"
          >
            Request review
          </Button>
          <Button
            disabled={selected.blockers > 0}
            onClick={() => {
              setApproveOpen(true);
            }}
          >
            Approve gate
          </Button>
          <Button variant="danger">Reject gate</Button>
        </div>
      </SideSheet>
      <Dialog
        confirmLabel="Step up and approve"
        description="Approval binds your identity to this release candidate, exact artefact digest and evidence manifest."
        onClose={() => {
          setApproveOpen(false);
        }}
        onConfirm={() => {
          setApproveOpen(false);
          setSheetOpen(false);
          notify("Gate approved", `${selected.name} approval was recorded for RC-2026.07.22.`);
        }}
        open={approveOpen}
        title={`Approve ${selected.name} gate`}
      >
        <Field label="Approval rationale">
          <TextArea rows={4} />
        </Field>
        <Banner title="Independent actor required" tone="warning">
          You cannot approve evidence you authored where separation of duty applies.
        </Banner>
      </Dialog>
    </PageState>
  );
}

const evidenceRows = [
  {
    artefact: "Android app bundle",
    digest: "sha256:58a9…b117",
    signer: "Release Signing HSM",
    signature: "Valid",
    provenance: "SLSA attestation",
    commit: "a19f7e4",
    promotion: "Build → Staging",
  },
  {
    artefact: "Backend image",
    digest: "sha256:7c2a…10e8",
    signer: "Cosign keyless",
    signature: "Valid",
    provenance: "GitHub OIDC",
    commit: "a19f7e4",
    promotion: "Build → Staging",
  },
  {
    artefact: "Admin-web image",
    digest: "sha256:14ff…9c21",
    signer: "Cosign keyless",
    signature: "Valid",
    provenance: "GitHub OIDC",
    commit: "a19f7e4",
    promotion: "Build → Staging",
  },
  {
    artefact: "Database migration bundle",
    digest: "sha256:921a…f031",
    signer: "Release Signing HSM",
    signature: "Valid",
    provenance: "Build manifest",
    commit: "a19f7e4",
    promotion: "Build only",
  },
  {
    artefact: "Evidence manifest",
    digest: "sha256:830d…e5a1",
    signer: "Release Manager",
    signature: "Pending",
    provenance: "Manifest v3",
    commit: "a19f7e4",
    promotion: "Not promoted",
  },
] as const;

export function ReleaseEvidencePage() {
  const {id = "RC-2026.07.22"} = useParams();
  const {notify, t} = useStudio();
  const [tab, setTab] = useState("Builds & signatures");
  const columns: readonly Column<(typeof evidenceRows)[number]>[] = [
    {key: "artefact", header: "Artefact", cell: (row) => <strong>{row.artefact}</strong>},
    {key: "digest", header: "Digest", cell: (row) => <code>{row.digest}</code>},
    {key: "signer", header: "Signer", cell: (row) => row.signer},
    {
      key: "signature",
      header: "Signature",
      cell: (row) => (
        <StatusBadge tone={row.signature === "Valid" ? "positive" : "warning"}>
          {row.signature}
        </StatusBadge>
      ),
    },
    {key: "provenance", header: "Provenance", cell: (row) => row.provenance},
    {key: "commit", header: "Source commit", cell: (row) => <code>{row.commit}</code>},
    {key: "promotion", header: "Promotion history", cell: (row) => row.promotion},
  ];
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify(
                  "Manifest verification complete",
                  "Four signatures are valid; one release-manager signature is missing.",
                  "warning",
                );
              }}
              variant="outlined"
            >
              Verify manifest
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Authorised download prepared",
                  "Selected evidence is packaged with a signed index.",
                  "info",
                );
              }}
              variant="outlined"
            >
              Download evidence
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Candidate comparison opened",
                  "RC-2026.07.22 was compared with RC-2026.07.21.",
                  "info",
                );
              }}
            >
              Compare candidates
            </Button>
          </>
        }
        description="Immutable evidence items retain owner, timestamp, environment, outcome and release digest. Corrections create a new reference."
        meta={
          <>
            <Badge>{id}</Badge>
            <Badge>Staging</Badge>
            <StatusBadge tone="warning">Missing signature</StatusBadge>
          </>
        }
        title={t("page.releaseEvidence")}
      />
      <div className="release-identity">
        <div>
          <span>Tagged commit</span>
          <strong>a19f7e4</strong>
        </div>
        <div>
          <span>Build time</span>
          <strong>22 Jul 2026 14:02Z</strong>
        </div>
        <div>
          <span>Android bundle</span>
          <strong>1.0.0 (100)</strong>
        </div>
        <div>
          <span>Backend image</span>
          <strong>sha256:7c2a…</strong>
        </div>
        <div>
          <span>Admin web</span>
          <strong>sha256:14ff…</strong>
        </div>
        <div>
          <span>Deployment</span>
          <strong>DEP-STG-441</strong>
        </div>
      </div>
      <Tabs
        active={tab}
        onChange={setTab}
        tabs={[
          "Builds & signatures",
          "SBOM & provenance",
          "Automated tests",
          "Security scans",
          "Penetration test",
          "Performance/load",
          "Backup/DR",
          "Accessibility & bilingual",
          "Legal/privacy",
          "Operations",
          "Approvals",
          "Deployment",
        ]}
      />
      {tab === "Builds & signatures" ? (
        <div className="dashboard-grid dashboard-grid--wide-left">
          <Card>
            <DataTable columns={columns} rowKey={(row) => row.artefact} rows={evidenceRows} />
          </Card>
          <Card>
            <CardHeader title="Evidence manifest" />
            <DetailList
              items={[
                {label: "Manifest SHA-256", value: <code>830d…e5a1</code>},
                {label: "Evidence schema", value: "v3"},
                {
                  label: "Missing artefacts",
                  value: <Badge tone="warning">1 approval signature</Badge>,
                },
                {label: "Failed checks", value: <Badge tone="positive">0</Badge>},
                {
                  label: "Expired reports",
                  value: <Badge tone="critical">Pen test expires in 6d</Badge>,
                },
                {label: "Approver status", value: "4 of 6"},
              ]}
            />
            <Banner title="Not fully valid" tone="warning">
              All build artefacts match the tagged commit, but the evidence manifest lacks the final
              Release Manager signature.
            </Banner>
            <Button
              onClick={() => {
                notify(
                  "Deployment linked",
                  "DEP-STG-441 is now anchored to this evidence manifest.",
                  "positive",
                );
              }}
            >
              Link deployment
            </Button>
          </Card>
        </div>
      ) : (
        <EvidenceCategory tab={tab} />
      )}
    </PageState>
  );
}

function EvidenceCategory({tab}: {readonly tab: string}) {
  return (
    <Card>
      <CardHeader
        subtitle="Every item is immutable; corrections create a superseding reference."
        title={tab}
      />
      <div className="evidence-list">
        <div>
          <StatusBadge tone="positive">Valid</StatusBadge>
          <div>
            <strong>{tab} evidence item 01</strong>
            <span>Owner: Quality Assurance · 22 Jul 2026 · Staging</span>
          </div>
          <code>EVID-0441</code>
        </div>
        <div>
          <StatusBadge tone="warning">Review</StatusBadge>
          <div>
            <strong>{tab} evidence item 02</strong>
            <span>Owner: Accountable team · review required</span>
          </div>
          <code>EVID-0442</code>
        </div>
        <div>
          <StatusBadge tone="neutral">Superseded</StatusBadge>
          <div>
            <strong>{tab} evidence item 00</strong>
            <span>Replaced by corrected immutable reference</span>
          </div>
          <code>EVID-0398</code>
        </div>
      </div>
    </Card>
  );
}
