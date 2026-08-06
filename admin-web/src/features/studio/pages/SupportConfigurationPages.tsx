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
  Switch,
  Tabs,
  TextArea,
  TextInput,
  Timeline,
} from "../../../components/Primitives";
import {featureFlags, runtimeConfig} from "../data";
import {PageState} from "../PageState";
import {useStudio} from "../StudioContext";

export function SupportAccountLookupPage() {
  const navigate = useNavigate();
  const {notify, t} = useStudio();
  const [identifierType, setIdentifierType] = useState("Account UUID");
  const [query, setQuery] = useState("ACC-7F19-4A22");
  const [searched, setSearched] = useState(true);
  const [tab, setTab] = useState("Account summary");

  const search = () => {
    setSearched(query.trim().length > 0);
    notify(
      "Lookup audited",
      `Purpose: Customer technical support · type: ${identifierType}`,
      "info",
    );
  };

  return (
    <PageState
      emptyAction={
        <Button
          onClick={() => {
            setSearched(true);
          }}
        >
          Run approved lookup
        </Button>
      }
      emptyDescription="Enter an exact approved identifier. Broad participant browsing is not available."
      emptyTitle="No support result selected"
    >
      <PageHeader
        description="Resolve account, authentication, queue and technical issues without exposing private vectors, assessment answers or restricted safety narratives."
        meta={<Badge tone="warning">Every lookup is logged</Badge>}
        title={t("page.accountLookup")}
      />
      <Card className="lookup-card">
        <div className="lookup-controls">
          <Field label="Search type">
            <Select
              value={identifierType}
              onChange={(event) => {
                setIdentifierType(event.target.value);
              }}
            >
              <option>Account UUID</option>
              <option>Public alias</option>
              <option>Session ID</option>
              <option>Battle ID</option>
              <option>Correlation ID</option>
            </Select>
          </Field>
          <Field
            hint="Exact identifiers only. Alias lookup may require disambiguation."
            label="Approved identifier"
          >
            <TextInput
              onChange={(event) => {
                setQuery(event.target.value);
              }}
              value={query}
            />
          </Field>
          <Field label="Access purpose">
            <Select defaultValue="Customer technical support">
              <option>Customer technical support</option>
              <option>Authentication recovery</option>
              <option>Incident investigation</option>
            </Select>
          </Field>
          <Button icon="search" onClick={search}>
            Run secure lookup
          </Button>
        </div>
        <Banner title="Privacy boundary" tone="neutral">
          No fuzzy browsing, raw IP address, private affinity vector, assessment answers or
          restricted moderation narrative is available to ordinary support.
        </Banner>
      </Card>
      {searched ? (
        <>
          <div className="stat-grid stat-grid--six">
            <StatCard
              detail="Curated avatar 14"
              icon="user"
              label="Public alias"
              tone="violet"
              value="QuietFalcon"
            />
            <StatCard
              detail="No active sanction"
              label="Account status"
              tone="positive"
              value="Active"
            />
            <StatCard
              detail="Assessment complete"
              label="Onboarding"
              tone="positive"
              value="Ready"
            />
            <StatCard detail="Exactly one queue language" label="Language" value="Arabic" />
            <StatCard
              detail="Android 1.0.0 (100)"
              label="Protocol"
              tone="positive"
              value="v1 compatible"
            />
            <StatCard detail="Email link available" label="Contact channel" value="Verified" />
          </div>
          <Tabs
            active={tab}
            onChange={setTab}
            tabs={[
              "Account summary",
              "Sessions",
              "Queue/reservation",
              "Battle technical state",
              "Notifications",
              "Support history",
            ]}
          />
          <div className="dashboard-grid dashboard-grid--wide-left">
            <Card>
              <CardHeader
                action={<StatusBadge tone="positive">Support-safe view</StatusBadge>}
                subtitle="ACC-7F19-4A22 · exact result"
                title="QuietFalcon"
              />
              <DetailList
                items={[
                  {label: "Account created", value: "12 Jul 2026"},
                  {
                    label: "Adult eligibility",
                    value: <StatusBadge tone="positive">Verified</StatusBadge>,
                  },
                  {label: "Latest sign-in", value: "22 Jul 2026 16:48 AST"},
                  {label: "Current presence", value: "Battle reconnect grace"},
                  {label: "Queue state", value: "Not waiting"},
                  {label: "Open support issue", value: "Audio reconnect after network handover"},
                  {
                    label: "Recent technical health",
                    value: <Badge tone="warning">Media reconnect degraded</Badge>,
                  },
                ]}
              />
              <div className="button-grid">
                <Button
                  onClick={() => navigate("/support/sessions/ACC-7F19-4A22")}
                  variant="outlined"
                >
                  Manage sessions
                </Button>
                <Button onClick={() => navigate("/support/technical/ACC-7F19-4A22")}>
                  Open technical state
                </Button>
                <Button
                  onClick={() => {
                    notify(
                      "Escalation created",
                      "Restricted safety review was requested without exposing its content.",
                      "warning",
                    );
                  }}
                  variant="text"
                >
                  Escalate restricted issue
                </Button>
              </div>
            </Card>
            <Card>
              <CardHeader title="Redacted or unavailable fields" />
              <ul className="redaction-list">
                <li>
                  <Badge tone="neutral">Redacted by policy</Badge>
                  <span>Affinity Vector values</span>
                </li>
                <li>
                  <Badge tone="neutral">Redacted by policy</Badge>
                  <span>Assessment answers</span>
                </li>
                <li>
                  <Badge tone="neutral">Restricted</Badge>
                  <span>Safety narratives</span>
                </li>
                <li>
                  <Badge tone="neutral">Not collected</Badge>
                  <span>Exact location</span>
                </li>
                <li>
                  <Badge tone="neutral">Not collected</Badge>
                  <span>Call recordings</span>
                </li>
              </ul>
            </Card>
          </div>
        </>
      ) : null}
    </PageState>
  );
}

const sessions = [
  {
    id: "SES-7A19",
    device: "Pixel 9 Pro",
    version: "Android 16 · 1.0.0",
    created: "20 Jul 08:18",
    lastSeen: "Now",
    current: "Current",
    region: "Saudi Central",
    auth: "Passkey",
    risk: "Normal",
    family: "Active",
    refresh: "Success 16:48",
    reason: "—",
  },
  {
    id: "SES-41D2",
    device: "Galaxy S24",
    version: "Android 15 · 1.0.0",
    created: "18 Jul 21:12",
    lastSeen: "22 Jul 09:31",
    current: "Other",
    region: "Saudi West",
    auth: "Google OIDC",
    risk: "Review",
    family: "Active",
    refresh: "Success 09:31",
    reason: "—",
  },
  {
    id: "SES-88B0",
    device: "Unknown Android",
    version: "Android 14 · 0.9.9",
    created: "15 Jul 11:03",
    lastSeen: "15 Jul 11:06",
    current: "Other",
    region: "Unknown band",
    auth: "Magic link",
    risk: "Revoked",
    family: "Revoked",
    refresh: "Reuse detected",
    reason: "Refresh-token reuse",
  },
] as const;

export function SessionSupportPage() {
  const {id = "ACC-7F19-4A22"} = useParams();
  const {notify, t} = useStudio();
  const [selected, setSelected] = useState<(typeof sessions)[number]>(sessions[0]);
  const [terminateOpen, setTerminateOpen] = useState(false);
  const [all, setAll] = useState(false);
  const columns: readonly Column<(typeof sessions)[number]>[] = [
    {key: "id", header: "Session", cell: (row) => <code>{row.id}</code>},
    {key: "device", header: "Device", cell: (row) => <strong>{row.device}</strong>},
    {key: "version", header: "Platform / app", cell: (row) => row.version},
    {key: "created", header: "Created", cell: (row) => row.created},
    {key: "lastSeen", header: "Last seen", cell: (row) => row.lastSeen},
    {
      key: "current",
      header: "Context",
      cell: (row) => (
        <Badge tone={row.current === "Current" ? "positive" : "neutral"}>{row.current}</Badge>
      ),
    },
    {key: "region", header: "Approximate region", cell: (row) => row.region},
    {key: "auth", header: "Authentication", cell: (row) => row.auth},
    {
      key: "risk",
      header: "Risk category",
      cell: (row) => (
        <StatusBadge
          tone={row.risk === "Normal" ? "positive" : row.risk === "Review" ? "warning" : "critical"}
        >
          {row.risk}
        </StatusBadge>
      ),
    },
  ];
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                setAll(false);
                setTerminateOpen(true);
              }}
              variant="outlined"
            >
              Terminate selected
            </Button>
            <Button
              onClick={() => {
                setAll(true);
                setTerminateOpen(true);
              }}
              variant="danger"
            >
              Terminate all sessions
            </Button>
          </>
        }
        description="Session support cannot impersonate participants and never exposes tokens, raw IP addresses or secret claims."
        meta={
          <>
            <Badge>{id}</Badge>
            <StatusBadge tone="positive">Account active</StatusBadge>
            <Badge tone="warning">Access is logged</Badge>
          </>
        }
        title={t("page.sessionSupport")}
      />
      <Banner title="Immediate effect" tone="warning">
        Revoking a session prevents new queue, reservation, battle-control and media-grant actions
        from that session. Existing server authority is preserved.
      </Banner>
      <Card>
        <DataTable
          columns={columns}
          onRowClick={setSelected}
          rowKey={(row) => row.id}
          rows={sessions}
        />
      </Card>
      <div className="dashboard-grid dashboard-grid--two">
        <Card>
          <CardHeader
            action={
              <Badge tone={selected.risk === "Revoked" ? "critical" : "info"}>{selected.id}</Badge>
            }
            title="Selected session detail"
          />
          <DetailList
            items={[
              {label: "Token family", value: selected.family},
              {label: "Recent refresh outcome", value: selected.refresh},
              {label: "Revocation reason", value: selected.reason},
              {label: "Current / other", value: selected.current},
              {label: "Approximate region band", value: selected.region},
              {label: "Raw IP", value: <Badge>Not displayed</Badge>},
            ]}
          />
        </Card>
        <Card>
          <CardHeader title="Support actions" />
          <div className="button-stack">
            <Button
              disabled={selected.risk === "Revoked"}
              onClick={() => {
                setAll(false);
                setTerminateOpen(true);
              }}
              variant="danger"
            >
              Terminate {selected.id}
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Security escalation created",
                  "A suspected-compromise case was opened for Security Operations.",
                  "critical",
                );
              }}
              variant="outlined"
            >
              Escalate suspected compromise
            </Button>
            <Button variant="text">Open authentication runbook</Button>
          </div>
          <Banner title="No participant impersonation" tone="neutral">
            Support can inspect approved state and revoke sessions but cannot sign in as the
            participant.
          </Banner>
        </Card>
      </div>
      <Dialog
        confirmLabel={all ? "Step up and terminate all" : "Terminate session"}
        danger
        description={
          all
            ? "All sessions will be revoked. Queue membership and new battle eligibility stop immediately."
            : `Session ${selected.id} will be revoked immediately.`
        }
        onClose={() => {
          setTerminateOpen(false);
        }}
        onConfirm={() => {
          setTerminateOpen(false);
          notify(
            "Sessions terminated",
            all ? "All account sessions were revoked." : `${selected.id} was revoked.`,
            "critical",
          );
        }}
        open={terminateOpen}
        title={all ? "Terminate all account sessions" : "Terminate selected session"}
      >
        <Field label="Revocation reason">
          <Select defaultValue="Support-requested security action">
            <option>Support-requested security action</option>
            <option>Suspected compromise</option>
            <option>Participant request</option>
          </Select>
        </Field>
        <Field label="Auditable note">
          <TextArea rows={3} />
        </Field>
      </Dialog>
    </PageState>
  );
}

export function TechnicalStatePage() {
  const {id = "ACC-7F19-4A22"} = useParams();
  const navigate = useNavigate();
  const {notify, t} = useStudio();
  const [correlation, setCorrelation] = useState("cor-92f7-b113");
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <SearchField
              aria-label="Correlation ID"
              onChange={(event) => {
                setCorrelation(event.target.value);
              }}
              value={correlation}
            />
            <Button
              onClick={() => {
                notify(
                  "Correlation search",
                  `${correlation} matched 7 redacted technical events.`,
                  "info",
                );
              }}
              variant="outlined"
            >
              Search
            </Button>
          </>
        }
        description="Diagnostic-only state derived from server authority. Hidden score, strike, vector, token and raw anti-abuse data is excluded."
        meta={<Badge>{id}</Badge>}
        title={t("page.technicalState")}
      />
      <div className="stat-grid stat-grid--four">
        <StatCard
          detail="Arabic · random mode"
          icon="assessment"
          label="Queue"
          tone="positive"
          value="Not waiting"
        />
        <StatCard
          detail="Expired normally"
          icon="gate"
          label="Match reservation"
          value="Released"
        />
        <StatCard
          detail="Round 7 · reconnect grace"
          icon="trophy"
          label="Battle control"
          tone="warning"
          value="Reconnecting"
        />
        <StatCard
          detail="TURN/TLS fallback"
          icon="support"
          label="Media"
          tone="warning"
          value="Degraded"
        />
      </div>
      <div className="technical-grid">
        <Card>
          <CardHeader title="Queue" />
          <DetailList
            items={[
              {label: "Partition", value: "random:ar:me-central"},
              {label: "Language", value: "Arabic"},
              {label: "Mode", value: "Random matching"},
              {label: "Joined", value: "Not currently queued"},
              {label: "Heartbeat age", value: "—"},
              {label: "Cooldown", value: "None"},
              {
                label: "Safe eligibility",
                value: <StatusBadge tone="positive">Eligible</StatusBadge>,
              },
            ]}
          />
        </Card>
        <Card>
          <CardHeader title="Reservation" />
          <DetailList
            items={[
              {label: "Reservation", value: <code>RSV-4C82</code>},
              {label: "Acceptance", value: "Both accepted"},
              {label: "Expiry", value: "Completed 17:31:20"},
              {label: "Release reason", value: "Battle created"},
            ]}
          />
        </Card>
        <Card>
          <CardHeader title="Battle control" />
          <DetailList
            items={[
              {label: "Battle", value: <code>BTL-73492</code>},
              {label: "State", value: <StatusBadge tone="warning">Reconnect grace</StatusBadge>},
              {label: "Round", value: "7 of 10"},
              {label: "Last sequence", value: "184"},
              {label: "Last acknowledged", value: "182"},
              {label: "Grace remaining", value: "41 seconds"},
              {label: "Hidden strikes", value: <Badge>Restricted until result</Badge>},
            ]}
          />
        </Card>
        <Card>
          <CardHeader title="Media" />
          <DetailList
            items={[
              {label: "Room state", value: "Reconnecting"},
              {label: "Grant expiry", value: "17:50:12"},
              {label: "Route", value: "TURN over TLS"},
              {label: "Original join", value: "2.6 seconds"},
              {label: "Packet loss", value: "Elevated bucket"},
              {label: "Jitter", value: "Moderate bucket"},
              {label: "Audio content", value: <Badge>Not available</Badge>},
            ]}
          />
        </Card>
      </div>
      <Card>
        <CardHeader
          action={
            <>
              <Button onClick={() => navigate(`/support/sessions/${id}`)} variant="outlined">
                Manage sessions
              </Button>
              <Button variant="text">Open reconnect runbook</Button>
            </>
          }
          subtitle="Payloads are redacted and correlation IDs are copy-safe."
          title="Recent technical events"
        />
        <Timeline
          items={[
            {
              title: "Media route changed",
              time: "17:43:19",
              detail: "Direct UDP → TURN/TLS · cor-92f7-b113",
              tone: "warning",
            },
            {
              title: "Control WebSocket disconnected",
              time: "17:43:21",
              detail: "Sequence 184 · ordinary network transition",
              tone: "warning",
            },
            {
              title: "Reconnect grace started",
              time: "17:43:22",
              detail: "Server state preserved · cor-92f7-b114",
              tone: "info",
            },
            {
              title: "Snapshot requested",
              time: "17:43:25",
              detail: "Last acknowledged sequence 182",
              tone: "neutral",
            },
            {
              title: "Media grant reissued",
              time: "17:43:28",
              detail: "Eligibility revalidated; token not displayed",
              tone: "positive",
            },
          ]}
        />
      </Card>
    </PageState>
  );
}

export function FeatureFlagsPage() {
  const {environment, notify, t} = useStudio();
  const [selected, setSelected] = useState<(typeof featureFlags)[number]>(featureFlags[0]);
  const [sheetOpen, setSheetOpen] = useState(false);
  const [flags, setFlags] = useState(() => featureFlags.map((item) => ({...item})));
  const columns: readonly Column<(typeof flags)[number]>[] = [
    {
      key: "key",
      header: "Flag key",
      cell: (row) => (
        <div className="primary-cell">
          <code>{row.key}</code>
          <small>{row.scope} control</small>
        </div>
      ),
    },
    {key: "type", header: "Type", cell: () => "boolean"},
    {
      key: "current",
      header: "Current",
      cell: (row) => (
        <StatusBadge
          tone={
            (environment === "PRODUCTION" ? row.production : row.staging) ? "positive" : "neutral"
          }
        >
          {(environment === "PRODUCTION" ? row.production : row.staging) ? "Enabled" : "Disabled"}
        </StatusBadge>
      ),
    },
    {
      key: "target",
      header: "Draft target",
      cell: (row) =>
        row.key === "catalogue.semanticZoom.enabled" ? (
          <Badge tone="warning">Enable 10%</Badge>
        ) : (
          <Badge>No draft</Badge>
        ),
    },
    {key: "scope", header: "Scope", cell: (row) => row.scope},
    {key: "owner", header: "Owner", cell: (row) => row.owner},
    {key: "changed", header: "Last changed", cell: (row) => row.changed},
    {key: "rollout", header: "Rollout", cell: (row) => row.rollout},
    {
      key: "safety",
      header: "Safety class",
      cell: (row) => (
        <Badge tone={row.key.includes("e2ee") ? "critical" : "neutral"}>
          {row.key.includes("e2ee") ? "Security locked" : "Standard"}
        </Badge>
      ),
    },
  ];
  const open = (row: (typeof flags)[number]) => {
    setSelected(row);
    setSheetOpen(true);
  };
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify(
                  "Draft saved",
                  "Typed flag changes were saved without changing runtime state.",
                );
              }}
              variant="outlined"
            >
              Save draft
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Approval requested",
                  "An independent production approver was assigned.",
                  "warning",
                );
              }}
            >
              Submit for approval
            </Button>
          </>
        }
        description="Typed, versioned flags with stale-write protection, rollout planning and independent production approval."
        meta={
          <>
            <Badge>{environment}</Badge>
            <Badge>Configuration v18</Badge>
          </>
        }
        title={t("page.featureFlags")}
      />
      <div className="list-toolbar">
        <SearchField placeholder="Search flag key or owner" />
        <div className="chip-row">
          <Chip selected>All domains</Chip>
          <Chip>Enabled</Chip>
          <Chip>Owner</Chip>
          <Chip>Release RC-2026.07.22</Chip>
        </div>
      </div>
      <Banner title="Protected controls" tone="warning">
        Safety, privacy, authentication and access-control flags cannot be weakened through ordinary
        experiment rollout.
      </Banner>
      <Card>
        <DataTable columns={columns} onRowClick={open} rowKey={(row) => row.key} rows={flags} />
      </Card>
      <SideSheet
        onClose={() => {
          setSheetOpen(false);
        }}
        open={sheetOpen}
        subtitle={`Version ${selected.version} · ${environment}`}
        title={selected.key}
      >
        <DetailList
          items={[
            {label: "Type", value: "boolean"},
            {label: "Owner", value: selected.owner},
            {label: "Affected services", value: selected.scope},
            {label: "Linked ADR", value: <code>ADR-0042</code>},
            {label: "Review date", value: "29 Jul 2026"},
          ]}
        />
        <div className="diff-card">
          <div>
            <span>Current</span>
            <strong>
              {(environment === "PRODUCTION" ? selected.production : selected.staging)
                ? "true"
                : "false"}
            </strong>
          </div>
          <div>
            <span>Proposed</span>
            <strong>
              {(environment === "PRODUCTION" ? selected.production : selected.staging)
                ? "false"
                : "true"}
            </strong>
          </div>
        </div>
        <Switch
          checked={environment === "PRODUCTION" ? selected.production : selected.staging}
          label="Typed boolean value"
          onChange={(checked) => {
            setFlags((current) =>
              current.map((item) =>
                item.key === selected.key
                  ? {...item, [environment === "PRODUCTION" ? "production" : "staging"]: checked}
                  : item,
              ),
            );
          }}
        />
        <Field label="Rollout plan">
          <Select defaultValue="10% then 50% then 100%">
            <option>10% then 50% then 100%</option>
            <option>Immediate controlled rollout</option>
            <option>Staging only</option>
          </Select>
        </Field>
        <Field label="Expiry / review date">
          <TextInput type="date" />
        </Field>
        <Field label="Change reason">
          <TextArea rows={4} />
        </Field>
        <Banner title="Production control" tone="neutral">
          Production application requires version match, step-up authentication and independent
          approval.
        </Banner>
        <div className="button-grid">
          <Button
            onClick={() => {
              notify("Flag draft saved", `${selected.key} draft v${selected.version + 1} saved.`);
            }}
            variant="outlined"
          >
            Save draft
          </Button>
          <Button>Submit for approval</Button>
          <Button variant="text">Roll back</Button>
        </div>
      </SideSheet>
    </PageState>
  );
}

const switchCards = [
  {
    key: "random",
    name: "Random matching",
    state: "ACTIVE",
    scope: "All regions",
    effect: "New random queue joins",
    active: "Preserve active battles",
    owner: "Matchmaking",
    changed: "18 Jul 10:12",
    runbook: "RB-MATCH-01",
  },
  {
    key: "competition",
    name: "Competition queues",
    state: "ACTIVE",
    scope: "All competitions",
    effect: "New competition queue joins",
    active: "Preserve active battles",
    owner: "Catalogue",
    changed: "18 Jul 10:12",
    runbook: "RB-MATCH-02",
  },
  {
    key: "battle",
    name: "New battles",
    state: "ACTIVE",
    scope: "Global",
    effect: "Reservations cannot create battles",
    active: "Existing battles continue",
    owner: "Battle",
    changed: "18 Jul 10:12",
    runbook: "RB-BTL-01",
  },
  {
    key: "audio",
    name: "Audio room creation",
    state: "DEGRADED",
    scope: "Saudi primary",
    effect: "New media grants use fallback",
    active: "Existing rooms preserved",
    owner: "Media",
    changed: "22 Jul 17:12",
    runbook: "RB-MEDIA-03",
  },
  {
    key: "score",
    name: "Peer scoring",
    state: "ACTIVE",
    scope: "Global",
    effect: "New score submissions",
    active: "Battle safe-pause required",
    owner: "Battle",
    changed: "18 Jul 10:12",
    runbook: "RB-BTL-04",
  },
  {
    key: "xp",
    name: "Progression awards",
    state: "ACTIVE",
    scope: "Global",
    effect: "New experience awards",
    active: "Results stored; award deferred",
    owner: "Progression",
    changed: "18 Jul 10:12",
    runbook: "RB-PROG-01",
  },
  {
    key: "content",
    name: "Content activation",
    state: "ACTIVE",
    scope: "Admin portal",
    effect: "New active content versions",
    active: "Participant catalogue unchanged",
    owner: "Content",
    changed: "18 Jul 10:12",
    runbook: "RB-CONT-05",
  },
] as const;

export function KillSwitchesPage() {
  const {environment, notify, t} = useStudio();
  const [selected, setSelected] = useState<(typeof switchCards)[number] | null>(null);
  return (
    <PageState>
      <PageHeader
        description="Emergency controls are explicit, impact-predicted and auditable. Destructive changes require incident context and step-up authentication."
        meta={
          <>
            <Badge tone={environment === "PRODUCTION" ? "warning" : "info"}>{environment}</Badge>
            <StatusBadge tone="warning">Active incident SEV-2</StatusBadge>
            <span className="header-timestamp">Verified 17:46 AST</span>
          </>
        }
        title={t("page.killSwitches")}
      />
      <Banner title="Configuration-service safe default" tone="neutral">
        If the control service is unavailable, each subsystem follows its documented fail-safe
        policy and incident runbook; the UI does not assume success.
      </Banner>
      <div className="kill-grid">
        {switchCards.map((item) => (
          <Card className={`kill-card kill-card--${item.state.toLowerCase()}`} key={item.key}>
            <div className="kill-card__header">
              <StatusBadge
                tone={
                  item.state === "ACTIVE"
                    ? "positive"
                    : item.state === "DEGRADED"
                      ? "warning"
                      : "critical"
                }
              >
                {item.state}
              </StatusBadge>
              <code>{item.runbook}</code>
            </div>
            <h2>{item.name}</h2>
            <DetailList
              items={[
                {label: "Scope", value: item.scope},
                {label: "Dependency effect", value: item.effect},
                {label: "Active-session impact", value: item.active},
                {label: "Owner", value: item.owner},
                {label: "Last change", value: item.changed},
              ]}
            />
            <div className="kill-card__actions">
              <Button
                onClick={() => {
                  setSelected(item);
                }}
                variant={item.state === "ACTIVE" ? "danger" : "outlined"}
              >
                {item.state === "ACTIVE" ? "Pause control" : "Change state"}
              </Button>
              <Button variant="text">Open runbook</Button>
            </div>
          </Card>
        ))}
      </div>
      <Dialog
        confirmLabel="Step up and invoke switch"
        danger
        {...(selected === null
          ? {}
          : {description: `Predicted impact: ${selected.effect}. ${selected.active}.`})}
        onClose={() => {
          setSelected(null);
        }}
        onConfirm={() => {
          const name = selected?.name ?? "Control";
          setSelected(null);
          notify(
            "Emergency control invoked",
            `${name} changed under incident SEV-2 with rollback conditions recorded.`,
            "critical",
          );
        }}
        open={selected !== null}
        title={`Change ${selected?.name ?? "emergency control"}`}
      >
        <Field label="Incident / change reason">
          <TextArea
            defaultValue="SEV-2 regional media degradation under active incident command."
            rows={3}
          />
        </Field>
        <div className="form-grid form-grid--two">
          <Field label="Duration">
            <Select defaultValue="30 minutes">
              <option>15 minutes</option>
              <option>30 minutes</option>
              <option>1 hour</option>
            </Select>
          </Field>
          <Field label="Approver">
            <Select defaultValue="Incident Commander">
              <option>Incident Commander</option>
              <option>Security Lead</option>
            </Select>
          </Field>
        </div>
        <Field label="Rollback condition">
          <TextArea
            defaultValue="Restore after media join success remains above 98% for 10 minutes."
            rows={3}
          />
        </Field>
      </Dialog>
    </PageState>
  );
}

export function RuntimeConfigurationPage() {
  const {environment, notify, t} = useStudio();
  const [category, setCategory] = useState("All");
  const [selected, setSelected] = useState<(typeof runtimeConfig)[number]>(runtimeConfig[0]);
  const [sheetOpen, setSheetOpen] = useState(false);
  const rows = useMemo(
    () => runtimeConfig.filter((row) => category === "All" || row.category === category),
    [category],
  );
  const columns: readonly Column<(typeof runtimeConfig)[number]>[] = [
    {key: "key", header: "Configuration key", cell: (row) => <code>{row.key}</code>},
    {
      key: "value",
      header: "Typed value",
      cell: (row) => (
        <div className="primary-cell">
          <strong>{row.value}</strong>
          <small>{row.type}</small>
        </div>
      ),
    },
    {key: "unit", header: "Unit", cell: (row) => row.unit},
    {
      key: "range",
      header: "Allowed range",
      cell: (row) => (
        <Badge tone={row.range.includes("Must") ? "warning" : "neutral"}>{row.range}</Badge>
      ),
    },
    {key: "source", header: "Effective source", cell: (row) => row.source},
    {key: "version", header: "Version", cell: (row) => `v${row.version}`},
    {
      key: "restart",
      header: "Restart",
      cell: (row) => (
        <Badge tone={row.restart === "Yes" ? "warning" : "neutral"}>{row.restart}</Badge>
      ),
    },
    {key: "owner", header: "Owner", cell: (row) => row.owner},
    {key: "changed", header: "Last changed", cell: (row) => row.changed},
  ];
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify(
                  "Version comparison opened",
                  "Configuration v41 and v42 were compared without exposing secrets.",
                  "info",
                );
              }}
              variant="outlined"
            >
              Compare versions
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Rollback draft created",
                  "Rollback creates a new configuration version; history remains immutable.",
                  "warning",
                );
              }}
            >
              Rollback to new version
            </Button>
          </>
        }
        description="Typed environment-scoped values aligned with the backend runtime_configuration envelope and optimistic versioning."
        meta={
          <>
            <Badge>{environment}</Badge>
            <Badge>Active configuration v42</Badge>
          </>
        }
        title={t("page.runtime")}
      />
      <div className="category-chips">
        {[
          "All",
          "Server",
          "Database",
          "Redis",
          "Authentication",
          "Queue",
          "Matchmaking",
          "Battle",
          "Media",
          "Security",
          "Retention",
          "Notifications",
          "Operational limits",
        ].map((item) => (
          <Chip
            key={item}
            onClick={() => {
              setCategory(item);
            }}
            selected={category === item}
          >
            {item}
          </Chip>
        ))}
      </div>
      <Banner title="Secrets are references only" tone="neutral">
        Secret-backed settings display reference, rotation and health status—not secret values.
        Unsafe defaults such as recording-enabled media or disabled TLS are rejected.
      </Banner>
      <Card>
        <DataTable
          columns={columns}
          onRowClick={(row) => {
            setSelected(row);
            setSheetOpen(true);
          }}
          rowKey={(row) => row.key}
          rows={rows}
        />
      </Card>
      <SideSheet
        onClose={() => {
          setSheetOpen(false);
        }}
        open={sheetOpen}
        subtitle={`schemaVersion 1 · optimistic version ${selected.version}`}
        title={selected.key}
      >
        <DetailList
          items={[
            {
              label: "Current typed envelope",
              value: <code>{`{"type":"${selected.type}","value":"${selected.value}"}`}</code>,
            },
            {label: "Environment", value: environment},
            {label: "Owner", value: selected.owner},
            {label: "Allowed range", value: selected.range},
            {label: "Restart required", value: selected.restart},
            {
              label: "Deployment propagation",
              value: <StatusBadge tone="positive">All instances</StatusBadge>,
            },
          ]}
        />
        <Field label="Proposed value">
          <TextInput defaultValue={selected.value} />
        </Field>
        <Banner title="Validation" tone={selected.range.includes("Must") ? "warning" : "positive"}>
          {selected.range.includes("Must")
            ? "Policy-locked value cannot be changed to an unsafe state."
            : "Value conforms to typed schema and dependency constraints."}
        </Banner>
        <Field label="Rollout plan">
          <TextArea
            defaultValue="Validate in staging, compare metrics, promote as a new version, observe for 15 minutes."
            rows={4}
          />
        </Field>
        <Field label="Change reason">
          <TextArea rows={3} />
        </Field>
        <div className="button-grid">
          <Button
            onClick={() => {
              notify(
                "Configuration draft saved",
                `${selected.key} proposed value saved as v${selected.version + 1}.`,
              );
            }}
            variant="outlined"
          >
            Save draft
          </Button>
          <Button
            onClick={() => {
              notify(
                "Approval requested",
                "Production configuration review and step-up are pending.",
                "warning",
              );
            }}
          >
            Submit for approval
          </Button>
        </div>
      </SideSheet>
    </PageState>
  );
}
