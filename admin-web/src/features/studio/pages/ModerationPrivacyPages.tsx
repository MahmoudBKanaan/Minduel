import {useMemo, useState} from "react";
import {useNavigate, useParams} from "react-router";
import {
  Badge,
  Banner,
  Button,
  Card,
  CardHeader,
  Chip,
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
  Stepper,
  Tabs,
  TextArea,
  TextInput,
  Timeline,
} from "../../../components/Primitives";
import {privacyRequests, reports} from "../data";
import {PageState} from "../PageState";
import {useStudio} from "../StudioContext";

function severityTone(value: string) {
  if (value === "Critical") return "critical" as const;
  if (value === "High") return "warning" as const;
  if (value === "Medium") return "info" as const;
  return "neutral" as const;
}

export function ReportQueuePage() {
  const navigate = useNavigate();
  const {notify, t} = useStudio();
  const [query, setQuery] = useState("");
  const rows = useMemo(
    () =>
      reports.filter((row) =>
        `${row.id} ${row.reason} ${row.alias}`.toLowerCase().includes(query.toLowerCase()),
      ),
    [query],
  );
  type Report = (typeof reports)[number];
  const columns: readonly Column<Report>[] = [
    {key: "id", header: "Case / report", cell: (row) => <code>{row.id}</code>},
    {
      key: "severity",
      header: "Severity",
      cell: (row) => <StatusBadge tone={severityTone(row.severity)}>{row.severity}</StatusBadge>,
    },
    {key: "reason", header: "Reason", cell: (row) => row.reason},
    {key: "alias", header: "Reported alias", cell: (row) => <strong>{row.alias}</strong>},
    {key: "reporter", header: "Reporter", cell: (row) => row.reporter},
    {key: "battle", header: "Battle context", cell: (row) => <code>{row.battle}</code>},
    {key: "received", header: "Received", cell: (row) => row.received},
    {
      key: "sla",
      header: "SLA",
      cell: (row) => (
        <Badge tone={row.severity === "Critical" ? "critical" : "warning"}>{row.sla}</Badge>
      ),
    },
    {key: "linked", header: "Linked", cell: (row) => row.linked},
    {key: "moderator", header: "Moderator", cell: (row) => row.moderator},
    {key: "status", header: "Status", cell: (row) => row.status},
  ];
  return (
    <PageState>
      <PageHeader
        actions={
          <Button
            onClick={() => {
              notify(
                "Queue assignment",
                "Eligible unassigned cases were assigned to your moderation queue.",
                "info",
              );
            }}
          >
            Assign next case
          </Button>
        }
        description="Privacy-minimised report triage. Calls are not recorded and spoken content cannot be reconstructed."
        meta={
          <>
            <Badge tone="positive">Staffed coverage active</Badge>
            <span className="header-timestamp">17:48 AST</span>
          </>
        }
        title={t("page.reports")}
      />
      <div className="stat-grid stat-grid--seven">
        <StatCard label="Critical" tone="critical" value="1" />
        <StatCard label="High" tone="warning" value="4" />
        <StatCard label="Medium" tone="info" value="9" />
        <StatCard label="Low" value="14" />
        <StatCard label="Unassigned" tone="warning" value="6" />
        <StatCard label="SLA at risk" tone="critical" value="3" />
        <StatCard label="Appeals pending" tone="violet" value="5" />
      </div>
      <Banner title="Evidence boundary" tone="neutral">
        No call recording exists. Queue previews contain only minimum case metadata; exact
        risk-model thresholds are never displayed.
      </Banner>
      <div className="list-toolbar">
        <SearchField
          onChange={(event) => {
            setQuery(event.target.value);
          }}
          placeholder="Search case ID, reason or exact alias"
          value={query}
        />
        <div className="chip-row">
          <Chip selected>All severity</Chip>
          <Chip>Reason</Chip>
          <Chip>Language</Chip>
          <Chip>Age</Chip>
          <Chip>Assignment</Chip>
          <Chip>Repeat signal</Chip>
          <Chip>Source</Chip>
        </div>
        <Button
          onClick={() => {
            notify(
              "Assigned",
              "Selected cases were assigned under the permitted bulk-assignment policy.",
            );
          }}
          variant="outlined"
        >
          Assign to me
        </Button>
      </div>
      <Card>
        <DataTable
          caption="Moderation report queue"
          columns={columns}
          onRowClick={(row) => navigate(`/moderation/reports/${row.id}`)}
          rowKey={(row) => row.id}
          rows={rows}
        />
      </Card>
      <div className="keyboard-help">
        <kbd>A</kbd>
        <span>Assign to me</span>
        <kbd>Enter</kbd>
        <span>Open case</span>
        <kbd>?</kbd>
        <span>Keyboard help</span>
      </div>
    </PageState>
  );
}

export function ModerationCasePage() {
  const {id = "RPT-8421"} = useParams();
  const {notify, t} = useStudio();
  const [tab, setTab] = useState("Overview");
  const [sanctionOpen, setSanctionOpen] = useState(false);
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify("Draft saved", "Case notes were encrypted and saved with an audit event.");
              }}
              variant="outlined"
            >
              Save draft
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Case resolved",
                  "The report was resolved with no participant sanction.",
                  "info",
                );
              }}
              variant="tonal"
            >
              Resolve with no action
            </Button>
            <Button
              onClick={() => {
                setSanctionOpen(true);
              }}
              variant="danger"
            >
              Issue sanction
            </Button>
          </>
        }
        description="Restricted case workspace. Significant sanctions and emergency escalation require step-up authentication."
        meta={
          <>
            <StatusBadge tone="critical">Critical</StatusBadge>
            <Badge>{id}</Badge>
            <Badge tone="warning">SLA 00:16</Badge>
            <Badge>Arabic</Badge>
          </>
        }
        title={t("page.moderationCase")}
      />
      <Banner title="No call recording exists" tone="warning">
        Minduel does not record battle audio or upload answer audio for scoring. Decisions must rely
        on permitted metadata and submitted reports.
      </Banner>
      <Tabs
        active={tab}
        onChange={setTab}
        tabs={["Overview", "Linked cases", "Account history", "Actions", "Audit"]}
      />
      <div className="case-workspace">
        <Card>
          <CardHeader subtitle="Immutable case chronology" title="Timeline" />
          <Timeline
            items={[
              {
                title: "Report submitted",
                time: "17:42:08",
                detail: "Reason: threat · optional note present",
                tone: "critical",
              },
              {
                title: "Reporter left battle",
                time: "17:42:12",
                detail: "Safety exit; no opponent agreement required",
                tone: "warning",
              },
              {
                title: "Immediate block created",
                time: "17:42:15",
                detail: "Future matching prevented",
                tone: "positive",
              },
              {
                title: "Case triaged Critical",
                time: "17:43:02",
                detail: "Automated signal category withheld",
                tone: "critical",
              },
              {
                title: "Assigned to current moderator",
                time: "17:45:31",
                detail: "Step-up valid until 18:00",
                tone: "info",
              },
            ]}
          />
        </Card>
        <Card>
          <CardHeader
            action={<Badge tone="warning">Sensitive Data Notice</Badge>}
            subtitle="Minimised evidence permitted for this role and purpose"
            title="Evidence"
          />
          <DetailList
            items={[
              {label: "Report reason", value: "Threat"},
              {label: "Reporter note", value: "Direct threat after disagreement in round 7."},
              {label: "Battle", value: <code>BTL-73492</code>},
              {label: "Round", value: "7 of 10"},
              {label: "Raw scores", value: "Reporter 42 · Reported 38"},
              {
                label: "Fairness summary",
                value: "2 disputed scores; current strike totals restricted",
              },
              {label: "Connection events", value: "Stable audio; reporter safety exit"},
              {label: "Block history", value: "1 new mutual-exclusion block"},
              {label: "Linked signals", value: "3 cases in 30 days"},
            ]}
          />
          <Banner title="Restricted narrative access logged" tone="neutral">
            Opening the reporter note created an immutable audit event tied to purpose “Moderation
            review”.
          </Banner>
        </Card>
        <Card>
          <CardHeader
            subtitle="Participant notice omits moderator identity and private signals"
            title="Decision"
          />
          <Field label="Finding">
            <Select defaultValue="Substantiated">
              <option>Substantiated</option>
              <option>Not substantiated</option>
              <option>Insufficient evidence</option>
            </Select>
          </Field>
          <Field label="Reason code">
            <Select defaultValue="Credible threat">
              <option>Credible threat</option>
              <option>Harassment</option>
              <option>Personal data exposure</option>
            </Select>
          </Field>
          <Field label="Evidence basis">
            <TextArea
              defaultValue="Reporter note, immediate block/leave sequence, repeat-case pattern and permitted battle metadata."
              rows={4}
            />
          </Field>
          <Field label="Sanction">
            <Select defaultValue="7-day suspension">
              <option>Warning</option>
              <option>24-hour restriction</option>
              <option>7-day suspension</option>
              <option>Permanent ban</option>
            </Select>
          </Field>
          <Field label="Internal notes">
            <TextArea
              placeholder="Never place secrets or unnecessary personal data here."
              rows={3}
            />
          </Field>
          <Button
            onClick={() => {
              setSanctionOpen(true);
            }}
            variant="danger"
          >
            Review sanction impact
          </Button>
          <Button variant="text">Escalate to Trust & Safety Lead</Button>
        </Card>
      </div>
      <Dialog
        confirmLabel="Step up and issue suspension"
        danger
        description="This revokes sessions, removes queue membership, safely terminates any active battle and creates appeal eligibility."
        onClose={() => {
          setSanctionOpen(false);
        }}
        onConfirm={() => {
          setSanctionOpen(false);
          notify(
            "Suspension issued",
            "Sessions revoked; queues cleared; participant notice scheduled.",
            "critical",
          );
        }}
        open={sanctionOpen}
        title="Confirm significant sanction"
      >
        <ul className="impact-list">
          <li>Revoke all active sessions</li>
          <li>Remove queue and reservation membership</li>
          <li>Safely terminate active battle if present</li>
          <li>Prevent new media grants</li>
          <li>Allow appeal until 29 Jul 2026</li>
        </ul>
        <Field label="Required reason">
          <TextArea rows={3} />
        </Field>
      </Dialog>
    </PageState>
  );
}

const appeals = [
  {
    id: "APL-2091",
    sanction: "Permanent ban",
    alias: "AmberTheory",
    decision: "18 Jul 2026",
    deadline: "25 Jul",
    submitted: "21 Jul 08:42",
    original: "M. Aziz",
    reviewer: "Unassigned",
    separation: "Valid",
    state: "New",
  },
  {
    id: "APL-2088",
    sanction: "30-day suspension",
    alias: "OpenMosaic",
    decision: "17 Jul 2026",
    deadline: "24 Jul",
    submitted: "20 Jul 15:31",
    original: "A. Rahman",
    reviewer: "N. Khalil",
    separation: "Valid",
    state: "In review",
  },
  {
    id: "APL-2082",
    sanction: "7-day suspension",
    alias: "BlueOrbit",
    decision: "15 Jul 2026",
    deadline: "22 Jul",
    submitted: "19 Jul 10:04",
    original: "N. Khalil",
    reviewer: "N. Khalil",
    separation: "Invalid",
    state: "Blocked",
  },
] as const;

export function AppealQueuePage() {
  const {notify, t} = useStudio();
  const [selected, setSelected] = useState<(typeof appeals)[number]>(appeals[0]);
  const [decision, setDecision] = useState("Uphold");
  const columns: readonly Column<(typeof appeals)[number]>[] = [
    {key: "id", header: "Appeal", cell: (row) => <code>{row.id}</code>},
    {
      key: "sanction",
      header: "Sanction",
      cell: (row) => (
        <Badge tone={row.sanction === "Permanent ban" ? "critical" : "warning"}>
          {row.sanction}
        </Badge>
      ),
    },
    {key: "alias", header: "Alias", cell: (row) => <strong>{row.alias}</strong>},
    {key: "decision", header: "Original decision", cell: (row) => row.decision},
    {key: "deadline", header: "Deadline", cell: (row) => row.deadline},
    {key: "submitted", header: "Submitted", cell: (row) => row.submitted},
    {key: "original", header: "Original moderator", cell: (row) => row.original},
    {key: "reviewer", header: "Appeal reviewer", cell: (row) => row.reviewer},
    {
      key: "separation",
      header: "Separation",
      cell: (row) => (
        <StatusBadge tone={row.separation === "Valid" ? "positive" : "critical"}>
          {row.separation}
        </StatusBadge>
      ),
    },
    {key: "state", header: "State", cell: (row) => row.state},
  ];
  const invalid = selected.separation === "Invalid";
  return (
    <PageState>
      <PageHeader
        description="Significant-sanction appeals require a different authorised reviewer and a reasoned participant notice."
        title={t("page.appeals")}
      />
      <div className="stat-grid stat-grid--five">
        <StatCard label="New" tone="info" value="5" />
        <StatCard label="Due soon" tone="warning" value="3" />
        <StatCard label="Overdue" tone="critical" value="1" />
        <StatCard label="Significant sanctions" tone="critical" value="4" />
        <StatCard label="Awaiting information" value="2" />
      </div>
      <div className="list-toolbar">
        <div className="chip-row">
          <Chip selected>All sanctions</Chip>
          <Chip>Language</Chip>
          <Chip>Deadline</Chip>
          <Chip>Assignment</Chip>
          <Chip>Eligibility</Chip>
        </div>
      </div>
      <Card>
        <DataTable
          columns={columns}
          onRowClick={setSelected}
          rowKey={(row) => row.id}
          rows={appeals}
        />
      </Card>
      <div className="review-workspace">
        <Card>
          <CardHeader
            action={
              <StatusBadge tone={invalid ? "critical" : "positive"}>
                {invalid ? "Separation invalid" : "Separation of duties valid"}
              </StatusBadge>
            }
            subtitle={`${selected.id} · appeal SLA due ${selected.deadline}`}
            title={selected.alias}
          />
          <DetailList
            items={[
              {label: "Original sanction", value: selected.sanction},
              {label: "Original decision", value: selected.decision},
              {label: "Policy version", value: "TSP-2026.4"},
              {label: "Prior notice", value: "Delivered in participant language"},
            ]}
          />
          <h3>Appellant statement</h3>
          <blockquote className="statement">
            “I believe the report misunderstood the context. I left the battle immediately and
            request a different reviewer.”
          </blockquote>
          <Timeline
            items={[
              {
                title: "Significant sanction issued",
                time: selected.decision,
                detail: `Decision maker: ${selected.original}`,
              },
              {
                title: "Appeal submitted",
                time: selected.submitted,
                detail: "Eligibility validated",
              },
              {
                title: "Review assignment",
                time: "Pending",
                detail: selected.reviewer,
                tone: invalid ? "critical" : "warning",
              },
            ]}
          />
        </Card>
        <Card>
          <CardHeader title="Appeal decision" />
          {invalid ? (
            <Banner title="Action disabled" tone="critical">
              The current reviewer made the original significant-sanction decision and cannot decide
              this appeal.
            </Banner>
          ) : null}
          <Field label="Decision">
            <Select
              disabled={invalid}
              value={decision}
              onChange={(event) => {
                setDecision(event.target.value);
              }}
            >
              <option>Uphold</option>
              <option>Modify</option>
              <option>Reverse</option>
              <option>Request clarification</option>
              <option>Escalate</option>
            </Select>
          </Field>
          <Field label="Reasoned decision">
            <TextArea
              disabled={invalid}
              placeholder="Explain the policy and evidence basis…"
              rows={5}
            />
          </Field>
          <Field label="Participant notice preview">
            <TextArea
              disabled={invalid}
              defaultValue="We reviewed your appeal independently. The notice will explain the outcome without exposing staff identity or private signals."
              rows={4}
            />
          </Field>
          <Button
            disabled={invalid}
            onClick={() => {
              notify(
                "Appeal decision recorded",
                `${decision} was recorded with immutable audit evidence.`,
              );
            }}
          >
            Record decision
          </Button>
        </Card>
      </div>
    </PageState>
  );
}

export function PrivacyRequestQueuePage() {
  const navigate = useNavigate();
  const {t} = useStudio();
  type Request = (typeof privacyRequests)[number];
  const columns: readonly Column<Request>[] = [
    {key: "id", header: "Request", cell: (row) => <code>{row.id}</code>},
    {key: "account", header: "Account reference", cell: (row) => row.account},
    {
      key: "type",
      header: "Type",
      cell: (row) => <Badge tone={row.type === "Deletion" ? "warning" : "info"}>{row.type}</Badge>,
    },
    {key: "received", header: "Received", cell: (row) => row.received},
    {
      key: "verification",
      header: "Verification",
      cell: (row) => (
        <StatusBadge tone={row.verification === "Verified" ? "positive" : "warning"}>
          {row.verification}
        </StatusBadge>
      ),
    },
    {
      key: "deadline",
      header: "Legal deadline",
      cell: (row) => (
        <div className="secondary-cell">
          <span>{row.deadline}</span>
          <small>29 days remaining</small>
        </div>
      ),
    },
    {key: "stage", header: "Current stage", cell: (row) => row.stage},
    {key: "processor", header: "Processors", cell: (row) => row.processor},
    {
      key: "retained",
      header: "Retained scope",
      cell: (row) => (
        <Badge tone={row.retained === "None" ? "neutral" : "warning"}>{row.retained}</Badge>
      ),
    },
    {key: "owner", header: "Owner", cell: (row) => row.owner},
  ];
  const open = (row: Request) => {
    if (row.type === "Deletion") navigate(`/privacy/deletions/${row.id}`);
    else if (row.type === "Access / export") navigate(`/privacy/exports/${row.id}`);
    else navigate(`/privacy/processors/${row.id}`);
  };
  return (
    <PageState>
      <PageHeader
        description="Verified rights requests with locale-safe deadlines, processor completion and honest retained-scope tracking."
        meta={<Badge tone="positive">Operating target: within 30 days</Badge>}
        title={t("page.privacyRequests")}
      />
      <div className="stat-grid stat-grid--seven">
        <StatCard label="Access / export" tone="info" value="6" />
        <StatCard label="Correction" value="2" />
        <StatCard label="Consent withdrawal" value="3" />
        <StatCard label="Deletion" tone="warning" value="5" />
        <StatCard label="Complaints" tone="warning" value="1" />
        <StatCard label="At risk of deadline" tone="critical" value="2" />
        <StatCard label="Processor failures" tone="critical" value="1" />
      </div>
      <Banner title="Minimum necessary identity" tone="neutral">
        Identifiers remain pseudonymous in the queue. Every detail view and restricted data access
        is audited.
      </Banner>
      <div className="list-toolbar">
        <SearchField placeholder="Search exact request ID or account reference" />
        <div className="chip-row">
          <Chip selected>All types</Chip>
          <Chip>Verification</Chip>
          <Chip>Jurisdiction</Chip>
          <Chip>Language</Chip>
          <Chip>Legal hold</Chip>
          <Chip>Processor dependency</Chip>
          <Chip>Status</Chip>
        </div>
      </div>
      <Card>
        <DataTable
          columns={columns}
          onRowClick={open}
          rowKey={(row) => row.id}
          rows={privacyRequests}
        />
      </Card>
    </PageState>
  );
}

export function ExportRequestPage() {
  const {id = "PRV-2026-117"} = useParams();
  const {notify, t} = useStudio();
  const [issueOpen, setIssueOpen] = useState(false);
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify(
                  "Package verified",
                  "Manifest, file list and SHA-256 were re-verified.",
                  "positive",
                );
              }}
              variant="outlined"
            >
              Verify package
            </Button>
            <Button
              onClick={() => {
                setIssueOpen(true);
              }}
            >
              Issue secure download
            </Button>
          </>
        }
        description="One-recipient, short-lived data export with exclusions, processor status and immutable delivery audit."
        meta={
          <>
            <Badge>{id}</Badge>
            <StatusBadge tone="positive">Identity verified</StatusBadge>
            <Badge tone="warning">Deadline 20 Aug</Badge>
          </>
        }
        title={t("page.exportRequest")}
      />
      <div className="detail-layout">
        <Card>
          <CardHeader subtitle="Current stage: quality checked" title="Request progress" />
          <Stepper
            steps={[
              {label: "Request received", state: "done", detail: "22 Jul 08:44"},
              {label: "Identity verified", state: "done", detail: "22 Jul 09:02"},
              {label: "Scope approved", state: "done", detail: "22 Jul 09:24"},
              {label: "Package generated", state: "done", detail: "22 Jul 10:18"},
              {label: "Quality checked", state: "current", detail: "Manifest verified"},
              {label: "Secure link issued", state: "pending"},
              {label: "Downloaded / expired", state: "pending"},
              {label: "Closed", state: "pending"},
            ]}
          />
        </Card>
        <div>
          <Card>
            <CardHeader title="Request control" />
            <DetailList
              items={[
                {label: "Owner", value: "M. Alotaibi"},
                {label: "Legal deadline", value: "20 Aug 2026"},
                {label: "Jurisdiction", value: "Saudi Arabia · PDPL"},
                {label: "Verification", value: <StatusBadge tone="positive">Verified</StatusBadge>},
              ]}
            />
          </Card>
          <Card>
            <CardHeader title="Exclusions" />
            <ul className="checklist">
              <li className="done">Other participants’ private data excluded</li>
              <li className="done">Raw audio not collected</li>
              <li className="done">Anti-abuse thresholds excluded</li>
              <li className="done">Internal security secrets excluded</li>
            </ul>
          </Card>
        </div>
      </div>
      <div className="dashboard-grid dashboard-grid--two">
        <Card>
          <CardHeader title="Approved export scope" />
          <div className="scope-grid">
            {[
              "Account and profile",
              "Assessment responses where disclosable",
              "Affinity Vector",
              "Battles and results",
              "Consent records",
              "Disclosable moderation data",
              "Support records",
            ].map((item) => (
              <label className="scope-item" key={item}>
                <input defaultChecked type="checkbox" />
                <span>{item}</span>
              </label>
            ))}
          </div>
        </Card>
        <Card>
          <CardHeader title="Package" />
          <DetailList
            items={[
              {label: "Format", value: "ZIP · JSON + CSV + PDF index"},
              {label: "Manifest", value: <code>manifest-v1.json</code>},
              {label: "File size", value: "8.4 MB"},
              {label: "SHA-256", value: <code>830d…e5a1</code>},
              {label: "Generated", value: "22 Jul 10:18 AST"},
              {label: "Link expiry", value: "24 hours after issue"},
            ]}
          />
          <Banner title="Ready for secure issue" tone="positive">
            All approved files match the manifest. Step-up authentication is required to issue the
            link.
          </Banner>
        </Card>
      </div>
      <Dialog
        confirmLabel="Step up and issue link"
        description="The link expires after 24 hours, is bound to one recipient and creates an immutable audit event."
        onClose={() => {
          setIssueOpen(false);
        }}
        onConfirm={() => {
          setIssueOpen(false);
          notify("Secure link issued", "The one-recipient link expires on 23 Jul at 18:00 AST.");
        }}
        open={issueOpen}
        title="Issue export download"
      >
        <Field label="Delivery channel">
          <Select defaultValue="Verified account email">
            <option>Verified account email</option>
          </Select>
        </Field>
        <Field label="Purpose confirmation">
          <TextArea defaultValue="Verified data-subject access request." rows={3} />
        </Field>
      </Dialog>
    </PageState>
  );
}

export function DeletionRequestPage() {
  const {id = "PRV-2026-118"} = useParams();
  const {notify, t} = useStudio();
  const [overrideOpen, setOverrideOpen] = useState(false);
  const stages = [
    {
      label: "Queue entry disabled",
      state: "done" as const,
      detail: "22 Jul 09:18 · evidence #D-01",
    },
    {label: "Active sessions revoked", state: "done" as const, detail: "22 Jul 09:18 · 2 sessions"},
    {
      label: "Active battle safely ended / detached",
      state: "done" as const,
      detail: "No active battle",
    },
    {label: "Profile removed / anonymised", state: "done" as const, detail: "22 Jul 09:21"},
    {label: "Assessment and vector removed", state: "done" as const, detail: "22 Jul 09:22"},
    {
      label: "Redis / cache / index records cleared",
      state: "done" as const,
      detail: "22 Jul 09:23",
    },
    {
      label: "Notifications / analytics identifiers removed",
      state: "done" as const,
      detail: "22 Jul 09:24",
    },
    {
      label: "Battle-integrity records anonymised",
      state: "done" as const,
      detail: "Opponent history preserved",
    },
    {label: "Processor deletions confirmed", state: "current" as const, detail: "3 of 4 confirmed"},
    {
      label: "Backup expiry / tombstone tracking",
      state: "pending" as const,
      detail: "Rolling expiry by 21 Aug",
    },
    {label: "User notified", state: "pending" as const, detail: "After processor completion"},
  ];
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify(
                  "Retry scheduled",
                  "The failed processor operation will retry at 18:15 AST.",
                  "info",
                );
              }}
              variant="outlined"
            >
              Retry failed stage
            </Button>
            <Button
              onClick={() => {
                setOverrideOpen(true);
              }}
              variant="danger"
            >
              Manual override
            </Button>
          </>
        }
        description="Deletion is orchestrated across durable data, ephemeral coordination, processors and rolling backup expiry."
        meta={
          <>
            <Badge>{id}</Badge>
            <StatusBadge tone="warning">In progress</StatusBadge>
            <Badge>Recovery window ended</Badge>
          </>
        }
        title={t("page.deletionRequest")}
      />
      <Banner title="Backup deletion is not immediate" tone="warning">
        The account is unavailable now; encrypted rolling backups expire by policy on 21 Aug 2026.
        The UI does not falsely claim immediate physical erasure.
      </Banner>
      <div className="detail-layout detail-layout--wide">
        <Card>
          <CardHeader
            subtitle="Per-stage status, last attempt, retry and evidence remain auditable"
            title="Deletion orchestration"
          />
          <Stepper steps={stages} />
        </Card>
        <div>
          <Card>
            <CardHeader title="Request facts" />
            <DetailList
              items={[
                {label: "Account", value: "ACC-•••-7192"},
                {label: "Verified", value: "22 Jul 09:15"},
                {label: "Received", value: "22 Jul 09:12"},
                {label: "Legal deadline", value: "20 Aug 2026"},
                {
                  label: "Live-use status",
                  value: <StatusBadge tone="positive">Disabled</StatusBadge>,
                },
              ]}
            />
          </Card>
          <Card>
            <CardHeader title="Lawfully retained scope" />
            <DetailList
              items={[
                {label: "Safety hold", value: <Badge tone="warning">Case HLD-4402</Badge>},
                {label: "Battle integrity", value: "Pseudonymised result records"},
                {label: "Backup tombstone", value: "Until rolling expiry"},
                {label: "Next review", value: "29 Jul 2026"},
                {label: "Approver", value: "Privacy Lead"},
              ]}
            />
          </Card>
        </div>
      </div>
      <Dialog
        confirmLabel="Step up and record override"
        danger
        description="Overrides cannot hide incomplete processor or backup work. A reason, evidence reference and permitted approver are mandatory."
        onClose={() => {
          setOverrideOpen(false);
        }}
        onConfirm={() => {
          setOverrideOpen(false);
          notify(
            "Override rejected",
            "The current role cannot mark an unconfirmed processor deletion complete.",
            "critical",
          );
        }}
        open={overrideOpen}
        title="High-risk deletion override"
      >
        <Field label="Override type">
          <Select defaultValue="Manual processor confirmation">
            <option>Manual processor confirmation</option>
            <option>Lawful hold exception</option>
          </Select>
        </Field>
        <Field label="Evidence reference">
          <TextInput placeholder="EVID-…" />
        </Field>
        <Field label="Reason">
          <TextArea rows={4} />
        </Field>
      </Dialog>
    </PageState>
  );
}

export function ProcessorOperationPage() {
  const {id = "PROC-7781"} = useParams();
  const {notify, t} = useStudio();
  const [sheetOpen, setSheetOpen] = useState(false);
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify(
                  "Retry queued",
                  "A bounded idempotent retry is scheduled with the provider.",
                  "info",
                );
              }}
              variant="outlined"
            >
              Retry
            </Button>
            <Button
              onClick={() => {
                setSheetOpen(true);
              }}
            >
              Mark confirmed with evidence
            </Button>
            <Button variant="danger">Escalate</Button>
          </>
        }
        description="External processor propagation is tracked without exposing API keys, raw payloads or unnecessary personal data."
        meta={
          <>
            <Badge>{id}</Badge>
            <StatusBadge tone="critical">Failed</StatusBadge>
            <Badge tone="warning">SLA overdue 2h 14m</Badge>
          </>
        }
        title={t("page.processorOperation")}
      />
      <div className="dashboard-grid dashboard-grid--two">
        <Card>
          <CardHeader title="Operation lifecycle" />
          <Stepper
            steps={[
              {label: "Scheduled", state: "done", detail: "22 Jul 09:25"},
              {label: "Sent", state: "done", detail: "Provider ref VND-44901"},
              {label: "Acknowledged", state: "done", detail: "22 Jul 09:26"},
              {label: "In progress", state: "done", detail: "22 Jul 10:03"},
              {label: "Confirmed", state: "failed", detail: "Provider timeout"},
              {label: "Escalated", state: "current", detail: "Privacy owner notified"},
            ]}
          />
        </Card>
        <Card>
          <CardHeader title="Processor contract" />
          <DetailList
            items={[
              {label: "Parent request", value: <code>PRV-2026-118</code>},
              {label: "Processor", value: "Regional Notification Provider"},
              {label: "Contractual role", value: "Processor"},
              {label: "Data region", value: "Saudi Arabia"},
              {
                label: "Transfer risk",
                value: <Badge tone="positive">No cross-border transfer</Badge>,
              },
              {label: "Operation", value: "Delete push-token identifiers"},
              {label: "Minimum scope", value: "Hashed account reference only"},
              {label: "Retry count", value: "3 of 5"},
              {label: "Next retry", value: "22 Jul 18:15 AST"},
            ]}
          />
        </Card>
      </div>
      <Card>
        <CardHeader
          action={<Button variant="text">View contract controls</Button>}
          title="Safe provider error"
        />
        <Banner title="Confirmation endpoint timed out" tone="critical">
          The provider acknowledged deletion work but did not return confirmation evidence within
          the contract SLA. No secret, raw payload or personal identifier is displayed.
        </Banner>
        <div className="detail-cards">
          <div>
            <span>Error category</span>
            <strong>PROVIDER_CONFIRMATION_TIMEOUT</strong>
          </div>
          <div>
            <span>Last attempt</span>
            <strong>17:41:09 AST</strong>
          </div>
          <div>
            <span>Next action</span>
            <strong>Retry, then vendor escalation</strong>
          </div>
          <div>
            <span>Evidence required</span>
            <strong>Signed confirmation reference</strong>
          </div>
        </div>
      </Card>
      <SideSheet
        onClose={() => {
          setSheetOpen(false);
        }}
        open={sheetOpen}
        subtitle="Manual confirmation requires external evidence and creates an immutable audit event."
        title="Record processor confirmation"
      >
        <Field label="Evidence reference">
          <TextInput placeholder="Provider certificate or case reference" />
        </Field>
        <Field label="Confirmation time">
          <TextInput defaultValue="2026-07-22T17:52:00+03:00" />
        </Field>
        <Field label="Operator reason">
          <TextArea rows={4} />
        </Field>
        <Button
          onClick={() => {
            setSheetOpen(false);
            notify("Confirmation recorded", "Processor evidence is linked to the privacy request.");
          }}
        >
          Step up and confirm
        </Button>
      </SideSheet>
    </PageState>
  );
}

const holds = [
  {
    id: "HLD-4402",
    status: "Active",
    type: "Safety hold",
    owner: "Trust & Safety Lead",
    review: "29 Jul 2026",
    scope: "Moderation case and minimal battle integrity",
    account: "ACC-•••-7192",
    expires: "22 Aug 2026",
  },
  {
    id: "HLD-4388",
    status: "Review due",
    type: "Legal hold",
    owner: "Privacy Legal",
    review: "23 Jul 2026",
    scope: "Specified audit events",
    account: "ACC-•••-1842",
    expires: "15 Sep 2026",
  },
  {
    id: "HLD-4310",
    status: "Released",
    type: "Safety hold",
    owner: "Trust & Safety Lead",
    review: "Closed",
    scope: "Case RPT-8021",
    account: "ACC-•••-0911",
    expires: "Released 15 Jul",
  },
] as const;

export function LegalHoldPage() {
  const {notify, t} = useStudio();
  const [selected, setSelected] = useState<(typeof holds)[number]>(holds[0]);
  const [changeOpen, setChangeOpen] = useState(false);
  const columns: readonly Column<(typeof holds)[number]>[] = [
    {key: "id", header: "Hold", cell: (row) => <code>{row.id}</code>},
    {
      key: "status",
      header: "Status",
      cell: (row) => (
        <StatusBadge
          tone={
            row.status === "Active"
              ? "warning"
              : row.status === "Review due"
                ? "critical"
                : "neutral"
          }
        >
          {row.status}
        </StatusBadge>
      ),
    },
    {key: "type", header: "Type", cell: (row) => row.type},
    {key: "owner", header: "Accountable owner", cell: (row) => row.owner},
    {key: "review", header: "Next mandatory review", cell: (row) => row.review},
    {key: "scope", header: "Scoped data", cell: (row) => row.scope},
    {key: "account", header: "Reference", cell: (row) => row.account},
    {key: "expires", header: "Expiry", cell: (row) => row.expires},
  ];
  return (
    <PageState>
      <PageHeader
        actions={
          <Button
            icon="plus"
            onClick={() => {
              setChangeOpen(true);
            }}
          >
            Create scoped hold
          </Button>
        }
        description="Holds must be scoped, time-limited, approved and reviewed. There is no indefinite duration option."
        meta={<Badge tone="warning">High-risk privacy control</Badge>}
        title={t("page.legalHolds")}
      />
      <Banner title="Holds must be scoped, time-limited and reviewed" tone="warning">
        Every creation, extension, broadening or release requires step-up authentication, a
        permitted role, reason and evidence reference.
      </Banner>
      <Card>
        <DataTable
          columns={columns}
          onRowClick={setSelected}
          rowKey={(row) => row.id}
          rows={holds}
        />
      </Card>
      <div className="review-workspace">
        <Card>
          <CardHeader
            action={<StatusBadge tone="warning">{selected.status}</StatusBadge>}
            subtitle={selected.id}
            title={selected.type}
          />
          <DetailList
            items={[
              {label: "Authority", value: "Approved safety preservation order"},
              {
                label: "Documented purpose",
                value: "Preserve specified evidence during significant-sanction appeal",
              },
              {label: "Affected account", value: selected.account},
              {label: "Start", value: "22 Jul 2026 09:20 AST"},
              {label: "Expiry", value: selected.expires},
              {label: "Review cadence", value: "Every 7 days"},
              {label: "Approvers", value: "Trust & Safety Lead · Privacy Operator"},
              {label: "Release condition", value: "Appeal finalised and retention review complete"},
            ]}
          />
          <div className="button-grid">
            <Button
              onClick={() => {
                setChangeOpen(true);
              }}
              variant="outlined"
            >
              Extend or narrow
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Hold review recorded",
                  "The mandatory review was recorded without broadening scope.",
                );
              }}
            >
              Record review
            </Button>
            <Button variant="danger">Release hold</Button>
          </div>
        </Card>
        <Card>
          <CardHeader title="Affected retention categories" />
          <ul className="checklist">
            <li className="done">Case decision and evidence references</li>
            <li className="done">Specified battle integrity metadata</li>
            <li>Raw audio — not collected</li>
            <li>Unrelated assessment answers — excluded</li>
            <li>Unrelated support history — excluded</li>
          </ul>
          <Timeline
            items={[
              {title: "Hold created", time: "22 Jul 09:20", detail: "Dual approval recorded"},
              {
                title: "Deletion conflict detected",
                time: "22 Jul 09:25",
                detail: "Deletion continues outside scoped hold",
                tone: "warning",
              },
              {
                title: "Next mandatory review",
                time: selected.review,
                detail: "Owner and Privacy Operator required",
                tone: "critical",
              },
            ]}
          />
        </Card>
      </div>
      <Dialog
        confirmLabel="Step up and submit for dual approval"
        danger
        description="Broad scope requires dual confirmation. An expiry and review date are mandatory."
        onClose={() => {
          setChangeOpen(false);
        }}
        onConfirm={() => {
          setChangeOpen(false);
          notify(
            "Hold submitted",
            "The scoped hold is waiting for an independent approver.",
            "warning",
          );
        }}
        open={changeOpen}
        title="Create or change legal/safety hold"
      >
        <div className="form-grid form-grid--two">
          <Field label="Hold type">
            <Select defaultValue="Safety hold">
              <option>Safety hold</option>
              <option>Legal hold</option>
            </Select>
          </Field>
          <Field label="Expiry date">
            <TextInput type="date" />
          </Field>
          <Field label="Next review">
            <TextInput type="date" />
          </Field>
          <Field label="Evidence reference">
            <TextInput placeholder="EVID-…" />
          </Field>
        </div>
        <Field label="Documented purpose">
          <TextArea rows={3} />
        </Field>
        <Field label="Scoped data categories">
          <TextArea rows={3} />
        </Field>
      </Dialog>
    </PageState>
  );
}
