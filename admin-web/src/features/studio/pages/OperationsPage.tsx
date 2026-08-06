import {useState} from "react";
import {useNavigate} from "react-router";
import {
  Badge,
  Banner,
  Button,
  Card,
  CardHeader,
  Chip,
  DataTable,
  type Column,
  PageHeader,
  Select,
  StatCard,
  StatusBadge,
  Timeline,
} from "../../../components/Primitives";
import {PageState} from "../PageState";
import {useStudio} from "../StudioContext";

const services = [
  {
    name: "Application APIs",
    status: "Healthy",
    value: "218 ms",
    detail: "p95 · 99.97% available",
    tone: "positive" as const,
    trend: "↓ 12 ms",
  },
  {
    name: "Matchmaking",
    status: "Healthy",
    value: "386 ms",
    detail: "p95 · 42 waiting",
    tone: "positive" as const,
    trend: "Stable",
  },
  {
    name: "Live Audio",
    status: "Degraded",
    value: "94.8%",
    detail: "join success · TURN 17%",
    tone: "warning" as const,
    trend: "↓ 1.2%",
  },
  {
    name: "Moderation",
    status: "Healthy",
    value: "11 cases",
    detail: "2 high priority",
    tone: "positive" as const,
    trend: "↓ 4",
  },
] as const;

const changeRows = [
  {
    time: "14:32",
    actor: "Amina Al-Harbi",
    action: "Feature flag updated",
    object: "matching.random.enabled",
    approval: "2-person",
    outcome: "Applied",
  },
  {
    time: "13:58",
    actor: "Huda Omar",
    action: "Export package verified",
    object: "PRV-2026-117",
    approval: "Step-up",
    outcome: "Complete",
  },
  {
    time: "12:47",
    actor: "Mazen Aziz",
    action: "Moderation case assigned",
    object: "RPT-8397",
    approval: "Standard",
    outcome: "Applied",
  },
  {
    time: "10:14",
    actor: "Rana Saleh",
    action: "Content review requested",
    object: "CMP-0032:v2",
    approval: "Independent",
    outcome: "Pending",
  },
] as const;

type ChangeRow = (typeof changeRows)[number];

export function OperationsPage() {
  const navigate = useNavigate();
  const {environment, notify, t} = useStudio();
  const [region, setRegion] = useState("me-central2");
  const [range, setRange] = useState("24h");
  const [lastRefresh, setLastRefresh] = useState("17:46:12");

  const columns: readonly Column<ChangeRow>[] = [
    {key: "time", header: "Time", cell: (row) => row.time},
    {key: "actor", header: "Actor", cell: (row) => <strong>{row.actor}</strong>},
    {key: "action", header: "Privileged change", cell: (row) => row.action},
    {key: "object", header: "Object", cell: (row) => <code>{row.object}</code>},
    {key: "approval", header: "Control", cell: (row) => <Badge tone="info">{row.approval}</Badge>},
    {
      key: "outcome",
      header: "Outcome",
      cell: (row) => (
        <StatusBadge
          tone={row.outcome === "Applied" || row.outcome === "Complete" ? "positive" : "warning"}
        >
          {row.outcome}
        </StatusBadge>
      ),
    },
  ];

  const refresh = () => {
    setLastRefresh(new Date().toLocaleTimeString("en-GB"));
    notify("Operational data refreshed", `Region ${region} · range ${range}`, "positive");
  };

  return (
    <PageState>
      <PageHeader
        actions={
          <div className="toolbar-group">
            <label className="compact-field">
              <span>Range</span>
              <Select
                value={range}
                onChange={(event) => {
                  setRange(event.target.value);
                }}
              >
                <option value="1h">Last hour</option>
                <option value="24h">Last 24 hours</option>
                <option value="7d">Last 7 days</option>
              </Select>
            </label>
            <label className="compact-field">
              <span>Region</span>
              <Select
                value={region}
                onChange={(event) => {
                  setRegion(event.target.value);
                }}
              >
                <option value="me-central2">Saudi production · Dammam</option>
              </Select>
            </label>
            <Button icon="refresh" onClick={refresh} variant="outlined">
              {t("common.refresh")}
            </Button>
          </div>
        }
        description="Privacy-safe summaries for application health, safety operations, release assurance and cost."
        meta={
          <>
            <Badge tone={environment === "PRODUCTION" ? "warning" : "info"}>{environment}</Badge>
            <span className="header-timestamp">Updated {lastRefresh} AST</span>
          </>
        }
        title={t("page.overview")}
      />

      <div className="stat-grid stat-grid--four">
        {services.map((service) => (
          <Card className={`service-card service-card--${service.tone}`} key={service.name}>
            <div className="service-card__header">
              <StatusBadge tone={service.tone}>{service.status}</StatusBadge>
              <button
                onClick={() => {
                  notify(
                    "Secure link",
                    `${service.name} operational console opened in a protected context.`,
                    "info",
                  );
                }}
                type="button"
              >
                Open system
              </button>
            </div>
            <h2>{service.name}</h2>
            <div className="service-card__metric">
              <strong>{service.value}</strong>
              <span>{service.trend}</span>
            </div>
            <p>{service.detail}</p>
            <div aria-label={`${service.name} seven point trend`} className="mini-trend" role="img">
              <span />
              <span />
              <span />
              <span />
              <span />
              <span />
              <span />
            </div>
          </Card>
        ))}
      </div>

      <div className="dashboard-grid dashboard-grid--two">
        <Card>
          <CardHeader
            action={
              <Button
                onClick={() => {
                  notify("Alert console", "Secure observability link prepared.", "info");
                }}
                variant="text"
              >
                Open alert console
              </Button>
            }
            subtitle="No active SEV-1 incidents"
            title="Alert summary"
          />
          <div className="severity-row">
            <div>
              <span>SEV-1</span>
              <strong>0</strong>
            </div>
            <div>
              <span>SEV-2</span>
              <strong>1</strong>
            </div>
            <div>
              <span>SEV-3</span>
              <strong>3</strong>
            </div>
            <div>
              <span>SEV-4</span>
              <strong>7</strong>
            </div>
          </div>
          <Banner title="No active critical incidents" tone="positive">
            All participant-facing services remain within the approved degraded-mode envelope.
          </Banner>
        </Card>
        <Card>
          <CardHeader
            action={
              <Button onClick={() => navigate("/release/gates")} variant="text">
                Open release gates
              </Button>
            }
            subtitle="RC-2026.07.22 · documentation alone is not readiness"
            title="Release-gate progress"
          />
          <div className="release-progress">
            <div>
              <strong>1</strong>
              <span>Passed</span>
            </div>
            <div>
              <strong>5</strong>
              <span>In review</span>
            </div>
            <div>
              <strong>3</strong>
              <span>Blocked</span>
            </div>
            <div>
              <strong>3</strong>
              <span>Pending</span>
            </div>
          </div>
          <div className="segmented-progress">
            <span className="segment segment--positive" />
            <span className="segment segment--warning" />
            <span className="segment segment--warning" />
            <span className="segment segment--critical" />
            <span className="segment segment--critical" />
            <span className="segment" />
          </div>
          <p className="muted-copy">
            Final production approval is disabled until every applicable gate has objective evidence
            and independent approvers.
          </p>
        </Card>
      </div>

      <div className="stat-grid stat-grid--six">
        <StatCard
          detail="Oldest: 2d 7h"
          icon="privacy"
          label="Privacy request aging"
          tone="warning"
          value="8 open"
        />
        <StatCard
          detail="Target < 30 min"
          icon="shield"
          label="Severe moderation"
          tone="positive"
          value="11 min"
        />
        <StatCard
          detail="P95 across partitions"
          icon="assessment"
          label="Queue age"
          value="38 sec"
        />
        <StatCard
          detail="3 reconnecting"
          icon="trophy"
          label="Active battles"
          tone="violet"
          value="1,284"
        />
        <StatCard
          detail="P95 join 2.7 sec"
          icon="support"
          label="Media join success"
          tone="warning"
          value="94.8%"
        />
        <StatCard
          detail="Within cost budget"
          icon="evidence"
          label="Cost per battle"
          tone="positive"
          value="SAR 0.19"
        />
      </div>

      <div className="dashboard-grid dashboard-grid--wide-left">
        <Card>
          <CardHeader
            action={
              <Button onClick={() => navigate("/audit")} variant="text">
                Search audit
              </Button>
            }
            subtitle="Immutable events · minimum necessary fields"
            title="Recent privileged changes"
          />
          <DataTable
            caption="Recent privileged changes"
            columns={columns}
            rowKey={(row) => `${row.time}-${row.object}`}
            rows={changeRows}
          />
        </Card>
        <Card>
          <CardHeader
            subtitle="Accountable reviews due in the next 48 hours"
            title="Upcoming operational reviews"
          />
          <Timeline
            items={[
              {
                title: "Moderation staffing handover",
                time: "Today · 19:00",
                detail: "Trust & Safety Lead · 30 minutes",
                tone: "warning",
              },
              {
                title: "Backup restoration evidence",
                time: "Tomorrow · 10:00",
                detail: "SRE and Security Auditor",
                tone: "info",
              },
              {
                title: "Arabic localisation gate",
                time: "Tomorrow · 14:30",
                detail: "Professional reviewer attendance required",
                tone: "critical",
              },
              {
                title: "Weekly production access review",
                time: "24 Jul · 09:00",
                detail: "Identity and System Administration",
                tone: "neutral",
              },
            ]}
          />
          <div className="chip-row">
            <Chip selected>Saudi primary</Chip>
            <Chip>All services</Chip>
            <Chip>24 hours</Chip>
          </div>
        </Card>
      </div>
    </PageState>
  );
}
