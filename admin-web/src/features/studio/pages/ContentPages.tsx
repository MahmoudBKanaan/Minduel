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
import {ACP1_APPROVAL_STATES, acp1PackMeta, acp1StatusTone, competitions} from "../data";
import {PageState} from "../PageState";
import {useStudio} from "../StudioContext";

function lifecycleTone(value: string) {
  if (value === "Active") return "positive" as const;
  if (value === "Suspended") return "critical" as const;
  if (value === "In review") return "warning" as const;
  return "neutral" as const;
}

export function CompetitionListPage() {
  const navigate = useNavigate();
  const {notify, t} = useStudio();
  const [query, setQuery] = useState("");
  const [activeFilter, setActiveFilter] = useState("All");
  const [createOpen, setCreateOpen] = useState(false);

  const filtered = useMemo(
    () =>
      competitions.filter((competition) => {
        const matchesQuery = `${competition.title} ${competition.id} ${competition.category}`
          .toLowerCase()
          .includes(query.toLowerCase());
        return matchesQuery && (activeFilter === "All" || competition.lifecycle === activeFilter);
      }),
    [activeFilter, query],
  );

  type Competition = (typeof competitions)[number];
  const columns: readonly Column<Competition>[] = [
    {
      key: "title",
      header: "Competition",
      cell: (row) => (
        <div className="primary-cell">
          <strong>{row.title}</strong>
          <code>{row.id}</code>
        </div>
      ),
    },
    {key: "version", header: "Version", cell: (row) => <Badge>{row.version}</Badge>},
    {key: "category", header: "Category", cell: (row) => row.category},
    {
      key: "language",
      header: "EN / AR",
      cell: (row) => (
        <div className="language-coverage">
          <span>EN {row.en}%</span>
          <span className={row.ar < 100 ? "coverage-warning" : ""}>AR {row.ar}%</span>
        </div>
      ),
    },
    {
      key: "questions",
      header: "Eligible questions",
      cell: (row) => (
        <div className="metric-cell">
          <strong>{row.questions}</strong>
          {row.questions < 10 ? (
            <Badge tone="critical">Blocked</Badge>
          ) : row.questions < 30 ? (
            <Badge tone="warning">Advisory</Badge>
          ) : null}
        </div>
      ),
    },
    {
      key: "lifecycle",
      header: "Lifecycle",
      cell: (row) => <StatusBadge tone={lifecycleTone(row.lifecycle)}>{row.lifecycle}</StatusBadge>,
    },
    {key: "window", header: "Activation", cell: (row) => row.window},
    {
      key: "safety",
      header: "Safety",
      cell: (row) => (
        <Badge tone={row.safety === "Standard" ? "neutral" : "warning"}>{row.safety}</Badge>
      ),
    },
    {
      key: "updated",
      header: "Last change",
      cell: (row) => (
        <div className="secondary-cell">
          <span>{row.editor}</span>
          <small>{row.updated}</small>
        </div>
      ),
    },
  ];

  return (
    <PageState
      emptyAction={
        <Button
          icon="plus"
          onClick={() => {
            setCreateOpen(true);
          }}
        >
          Create competition
        </Button>
      }
      emptyDescription="Create the first bilingual, reviewed competition draft."
      emptyTitle="No competitions yet"
    >
      <PageHeader
        actions={
          <Button
            icon="plus"
            onClick={() => {
              setCreateOpen(true);
            }}
          >
            Create competition
          </Button>
        }
        description="Create, localise, review, version, activate, suspend and retire participant competition content."
        meta={<Badge tone="info">1,000 catalogue capacity target</Badge>}
        title={t("page.competitions")}
      />
      <div className="list-toolbar">
        <SearchField
          label="Search competitions"
          onChange={(event) => {
            setQuery(event.target.value);
          }}
          placeholder="Search title, ID or category"
          value={query}
        />
        <div className="chip-row">
          {["All", "Active", "Draft", "In review", "Suspended"].map((filter) => (
            <Chip
              key={filter}
              onClick={() => {
                setActiveFilter(filter);
              }}
              selected={activeFilter === filter}
            >
              {filter}
            </Chip>
          ))}
          <Chip>Language incomplete</Chip>
          <Chip>Safety class</Chip>
          <Chip>Content warning</Chip>
        </div>
        <Button
          onClick={() => {
            notify(
              "Export prepared",
              "A formula-safe CSV export was generated for authorised catalogue fields.",
              "info",
            );
          }}
          variant="outlined"
        >
          Export CSV
        </Button>
      </div>
      <div className="summary-strip">
        <div>
          <strong>2</strong>
          <span>Active</span>
        </div>
        <div>
          <strong>1</strong>
          <span>Draft</span>
        </div>
        <div>
          <strong>1</strong>
          <span>In review</span>
        </div>
        <div>
          <strong>1</strong>
          <span>Suspended</span>
        </div>
        <div>
          <strong>0</strong>
          <span>Retired</span>
        </div>
      </div>
      <Card>
        <DataTable
          caption="Competition catalogue"
          columns={columns}
          onRowClick={(row) => navigate(`/content/competitions/${row.id}`)}
          rowKey={(row) => row.id}
          rows={filtered}
        />
        <div className="table-footer">
          <span>
            Showing {filtered.length} of {competitions.length} competitions
          </span>
          <div>
            <button type="button">Previous</button>
            <strong>1</strong>
            <button type="button">Next</button>
          </div>
        </div>
      </Card>
      <Dialog
        confirmLabel="Create draft"
        description="A stable ID and version 1 draft will be created. Activation still requires independent review."
        onClose={() => {
          setCreateOpen(false);
        }}
        onConfirm={() => {
          setCreateOpen(false);
          notify("Draft created", "Competition CMP-0042 v1 is ready for bilingual editing.");
          navigate("/content/competitions/CMP-0042");
        }}
        open={createOpen}
        title="Create competition draft"
      >
        <div className="form-grid">
          <Field label="English working title">
            <TextInput defaultValue="New intellectual competition" />
          </Field>
          <Field label="Category">
            <Select defaultValue="Society">
              <option>Society</option>
              <option>Technology</option>
              <option>Science</option>
              <option>Culture</option>
            </Select>
          </Field>
        </div>
      </Dialog>
    </PageState>
  );
}

const affinityDimensions = [
  "Evidence orientation",
  "Novelty seeking",
  "Tradition orientation",
  "Systems thinking",
  "Pragmatism",
  "Abstract reasoning",
  "Risk tolerance",
  "Cooperation",
  "Competitive drive",
  "Social energy",
  "Reflective pace",
  "Directness",
  "Empathy",
  "Humour",
  "Structure preference",
  "Ambiguity tolerance",
  "Moral certainty",
  "Pluralism",
  "Future focus",
  "Historical interest",
  "Technical depth",
  "Creative expression",
  "Economic focus",
  "Environmental focus",
  "Local orientation",
  "Global orientation",
  "Debate intensity",
  "Consensus seeking",
  "Personal disclosure",
  "Privacy preference",
  "Challenge appetite",
  "Learning orientation",
] as const;

export function CompetitionEditorPage() {
  const {id = "CMP-0018"} = useParams();
  const navigate = useNavigate();
  const {notify} = useStudio();
  const [activeTab, setActiveTab] = useState("Overview");
  const [dirty, setDirty] = useState(false);
  const [activateOpen, setActivateOpen] = useState(false);
  const record = competitions.find((item) => item.id === id) ?? competitions[0];

  const save = () => {
    setDirty(false);
    notify("Draft saved", `${id} was saved as an auditable draft version.`);
  };

  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button disabled={!dirty} onClick={save} variant="outlined">
              Save draft
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Review requested",
                  "Independent bilingual review has been assigned.",
                  "info",
                );
              }}
              variant="tonal"
            >
              Submit for review
            </Button>
            <Button
              onClick={() => {
                setActivateOpen(true);
              }}
            >
              Activate
            </Button>
          </>
        }
        description="Active versions are immutable. Material changes create a new controlled draft version."
        eyebrow={
          <button
            className="breadcrumb-link"
            onClick={() => navigate("/content/competitions")}
            type="button"
          >
            Content / Competitions / {id}
          </button>
        }
        meta={
          <>
            <StatusBadge tone={lifecycleTone(record.lifecycle)}>{record.lifecycle}</StatusBadge>
            <Badge>{id}</Badge>
            <Badge>{record.version}</Badge>
            {dirty ? (
              <Badge tone="warning">Unsaved changes</Badge>
            ) : (
              <Badge tone="positive">Saved</Badge>
            )}
          </>
        }
        title={record.title}
      />
      <Tabs
        active={activeTab}
        onChange={setActiveTab}
        tabs={[
          "Overview",
          "English & Arabic",
          "Affinity profile",
          "Question pool",
          "Safety",
          "Source & licence",
          "Versions & audit",
        ]}
      />
      {activeTab === "Overview" ? (
        <div className="editor-layout">
          <div className="editor-main">
            <Card>
              <CardHeader
                subtitle="Internal fields used to govern the version. Public copy is managed in localisation."
                title="Core details"
              />
              <div className="form-grid form-grid--three">
                <Field label="English working title">
                  <TextInput
                    defaultValue={record.title}
                    onChange={() => {
                      setDirty(true);
                    }}
                  />
                </Field>
                <Field label="Category">
                  <Select
                    defaultValue={record.category}
                    onChange={() => {
                      setDirty(true);
                    }}
                  >
                    <option>{record.category}</option>
                    <option>Technology</option>
                    <option>Society</option>
                    <option>Science</option>
                  </Select>
                </Field>
                <Field label="Subcategory">
                  <TextInput
                    defaultValue="Ethics and society"
                    onChange={() => {
                      setDirty(true);
                    }}
                  />
                </Field>
                <Field label="Difficulty">
                  <Select defaultValue="Balanced">
                    <option>Accessible</option>
                    <option>Balanced</option>
                    <option>Advanced</option>
                  </Select>
                </Field>
                <Field label="Expected duration">
                  <TextInput defaultValue="18" inputMode="numeric" />
                  <span className="input-suffix">minutes</span>
                </Field>
                <Field label="Tags">
                  <TextInput defaultValue="technology, ethics, society" />
                </Field>
                <Field label="Minimum question pool">
                  <TextInput defaultValue="10" inputMode="numeric" />
                </Field>
                <Field label="Target question pool">
                  <TextInput defaultValue="30" inputMode="numeric" />
                </Field>
                <Field label="Activation window">
                  <TextInput defaultValue="Always active" />
                </Field>
              </div>
              <div className="form-grid form-grid--two">
                <Field label="Adult-policy class">
                  <Select defaultValue="Adult intellectual discussion">
                    <option>Adult intellectual discussion</option>
                    <option>Sensitive current affairs</option>
                  </Select>
                </Field>
                <Field label="Content warning">
                  <Select defaultValue="No warning">
                    <option>No warning</option>
                    <option>Contextual warning</option>
                    <option>Strong warning</option>
                  </Select>
                </Field>
              </div>
              <Field
                hint="Required for every material version change and included in audit evidence."
                label="Internal change reason"
              >
                <TextArea
                  defaultValue="Clarified activation requirements and expanded bilingual question coverage."
                  rows={3}
                />
              </Field>
            </Card>
            <Card>
              <CardHeader
                subtitle="Participant-facing appearance. Hidden affinity weights are never exposed."
                title="Public preview"
              />
              <div className="public-preview">
                <div className="public-preview__art">
                  <span>01</span>
                  <div />
                </div>
                <div>
                  <Badge tone="violet">Technology</Badge>
                  <h3>{record.title}</h3>
                  <p>
                    Explore how societies should balance innovation, fairness and public
                    responsibility.
                  </p>
                  <div className="preview-meta">
                    <span>10 rounds</span>
                    <span>≈ 18 minutes</span>
                    <span>English · العربية</span>
                  </div>
                </div>
              </div>
            </Card>
          </div>
          <aside className="editor-rail">
            <Card>
              <CardHeader title="Lifecycle checklist" />
              <ul className="checklist">
                <li className="done">English copy complete</li>
                <li className="done">Arabic human review complete</li>
                <li className="done">46 eligible questions</li>
                <li className="done">Safety classification approved</li>
                <li>Independent final approval</li>
                <li>Step-up activation</li>
              </ul>
            </Card>
            <Card>
              <CardHeader title="Version ownership" />
              <DetailList
                items={[
                  {label: "Author", value: "Noura Haddad"},
                  {label: "Arabic reviewer", value: "Layla Karim"},
                  {label: "Safety reviewer", value: "Mazen Aziz"},
                  {label: "Final approver", value: "Not assigned"},
                ]}
              />
            </Card>
            <Card>
              <CardHeader title="Validation" />
              <Banner title="One approval remains" tone="warning">
                Activation is blocked until an independent Content Reviewer approves this version.
              </Banner>
              <Switch
                checked={false}
                disabled
                label="Emergency kill switch"
                onChange={() => undefined}
              />
            </Card>
          </aside>
        </div>
      ) : activeTab === "English & Arabic" ? (
        <LocalisationPanel />
      ) : activeTab === "Affinity profile" ? (
        <AffinityPanel />
      ) : activeTab === "Question pool" ? (
        <QuestionPoolPanel navigate={navigate} />
      ) : (
        <PlaceholderTab activeTab={activeTab} />
      )}
      <Dialog
        confirmLabel="Step up and activate"
        description="Activation creates an immutable active version and an audit event. A different authorised approver is required."
        onClose={() => {
          setActivateOpen(false);
        }}
        onConfirm={() => {
          setActivateOpen(false);
          notify(
            "Activation blocked",
            "Independent approval is still missing. No production state changed.",
            "warning",
          );
        }}
        open={activateOpen}
        title="Activate competition version"
      >
        <Banner title="Independent approval required" tone="warning">
          You authored or edited this version. You cannot provide its final approval.
        </Banner>
        <Field label="Activation reason">
          <TextArea defaultValue="Approved controlled activation after validation." rows={3} />
        </Field>
      </Dialog>
    </PageState>
  );
}

function LocalisationPanel() {
  const [equivalent, setEquivalent] = useState(true);
  return (
    <div className="bilingual-grid">
      <Card>
        <CardHeader title="English · LTR" />
        <Field label="Participant title">
          <TextInput defaultValue="Ethical technology choices" />
        </Field>
        <Field label="Introduction">
          <TextArea
            defaultValue="Explore how societies should balance innovation, fairness and public responsibility."
            rows={7}
          />
        </Field>
        <Badge tone="positive">Professionally reviewed</Badge>
      </Card>
      <Card className="rtl-panel">
        <CardHeader title="العربية · RTL" />
        <Field label="عنوان المشارك">
          <TextInput defaultValue="الخيارات الأخلاقية في التقنية" dir="rtl" />
        </Field>
        <Field label="المقدمة">
          <TextArea
            defaultValue="استكشف كيف يمكن للمجتمعات الموازنة بين الابتكار والعدالة والمسؤولية العامة."
            dir="rtl"
            rows={7}
          />
        </Field>
        <Badge tone="positive">تمت المراجعة المهنية</Badge>
      </Card>
      <Card className="bilingual-grid__full">
        <CardHeader title="Equivalence notes" />
        <Switch
          checked={equivalent}
          label="Meaning, tone and safety boundaries are equivalent"
          onChange={setEquivalent}
        />
        <TextArea
          defaultValue="Arabic copy is independently reviewed; examples were localised rather than translated literally."
          rows={3}
        />
      </Card>
    </div>
  );
}

function AffinityPanel() {
  const [neutral, setNeutral] = useState(false);
  return (
    <Card>
      <CardHeader
        action={<Switch checked={neutral} label="Neutral target" onChange={setNeutral} />}
        subtitle="Exactly 32 versioned values in [-1, 1]. These weights are never shown to participants."
        title="Pair-aligned affinity target"
      />
      <div className="affinity-matrix">
        {affinityDimensions.map((dimension, index) => (
          <label className="affinity-item" key={dimension}>
            <span>
              {String(index + 1).padStart(2, "0")}. {dimension}
            </span>
            <input
              disabled={neutral}
              max="1"
              min="-1"
              step="0.1"
              type="range"
              defaultValue={index % 5 === 0 ? "0.6" : index % 3 === 0 ? "-0.3" : "0"}
            />
            <output>
              {neutral ? "0.0" : index % 5 === 0 ? "+0.6" : index % 3 === 0 ? "−0.3" : "0.0"}
            </output>
          </label>
        ))}
      </div>
    </Card>
  );
}

function QuestionPoolPanel({navigate}: {readonly navigate: ReturnType<typeof useNavigate>}) {
  const rows = [
    {
      id: "Q-1042",
      en: "Should public algorithms be explainable?",
      ar: "هل ينبغي أن تكون الخوارزميات العامة قابلة للتفسير؟",
      eligible: "Eligible",
      coverage: "EN + AR",
      safety: "Standard",
    },
    {
      id: "Q-1048",
      en: "When should innovation be delayed?",
      ar: "متى ينبغي تأجيل الابتكار؟",
      eligible: "Eligible",
      coverage: "EN + AR",
      safety: "Advisory",
    },
    {
      id: "Q-1064",
      en: "Who should own data produced by smart cities?",
      ar: "من يجب أن يمتلك البيانات التي تنتجها المدن الذكية؟",
      eligible: "Review",
      coverage: "EN only",
      safety: "Standard",
    },
  ] as const;
  const columns: readonly Column<(typeof rows)[number]>[] = [
    {key: "id", header: "ID", cell: (row) => <code>{row.id}</code>},
    {key: "en", header: "English", cell: (row) => row.en},
    {key: "ar", header: "Arabic", cell: (row) => <span dir="rtl">{row.ar}</span>},
    {
      key: "coverage",
      header: "Coverage",
      cell: (row) => (
        <Badge tone={row.coverage === "EN + AR" ? "positive" : "warning"}>{row.coverage}</Badge>
      ),
    },
    {
      key: "eligible",
      header: "Eligibility",
      cell: (row) => (
        <StatusBadge tone={row.eligible === "Eligible" ? "positive" : "warning"}>
          {row.eligible}
        </StatusBadge>
      ),
    },
    {key: "safety", header: "Safety", cell: (row) => row.safety},
  ];
  return (
    <Card>
      <CardHeader
        action={
          <Button icon="plus" onClick={() => navigate("/content/questions/Q-NEW")}>
            Create question
          </Button>
        }
        subtitle="46 eligible · 2 awaiting localisation · 1 safety review"
        title="Question pool"
      />
      <DataTable
        columns={columns}
        onRowClick={(row) => navigate(`/content/questions/${row.id}`)}
        rowKey={(row) => row.id}
        rows={rows}
      />
    </Card>
  );
}

function PlaceholderTab({activeTab}: {readonly activeTab: string}) {
  return (
    <Card>
      <CardHeader title={activeTab} />
      <Banner title="Controlled workspace" tone="info">
        This section is connected to version, evidence and independent approval controls. Changes
        create a new immutable version reference.
      </Banner>
      <Timeline
        items={[
          {
            title: "Version v4 created",
            time: "18 Jul 2026",
            detail: "Source and licence records preserved.",
          },
          {
            title: "Arabic equivalence approved",
            time: "19 Jul 2026",
            detail: "Independent bilingual reviewer.",
          },
          {
            title: "Safety classification updated",
            time: "21 Jul 2026",
            detail: "Change requires final approval.",
            tone: "warning",
          },
        ]}
      />
    </Card>
  );
}

export function QuestionEditorPage() {
  const {id = "Q-1042"} = useParams();
  const navigate = useNavigate();
  const {notify, t} = useStudio();
  const [neutral, setNeutral] = useState(false);
  const [suspendOpen, setSuspendOpen] = useState(false);

  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                notify("Question draft saved", `${id} v3 was saved.`);
              }}
              variant="outlined"
            >
              Save draft
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Review requested",
                  "A reviewer who did not author this version has been assigned.",
                  "info",
                );
              }}
            >
              Submit for review
            </Button>
            <Button
              onClick={() => {
                setSuspendOpen(true);
              }}
              variant="danger"
            >
              Emergency suspend
            </Button>
          </>
        }
        description="No AI answer key, model-generated score or hidden scoring rubric is stored or displayed."
        eyebrow={
          <button
            className="breadcrumb-link"
            onClick={() => navigate("/content/competitions/CMP-0018")}
            type="button"
          >
            Content / Questions / {id}
          </button>
        }
        meta={
          <>
            <Badge>{id}</Badge>
            <Badge>v3</Badge>
            <StatusBadge tone="warning">Draft</StatusBadge>
          </>
        }
        title={t("page.questionEditor")}
      />
      <div className="editor-layout">
        <div className="editor-main">
          <div className="bilingual-grid">
            <Card>
              <CardHeader subtitle="LTR · participant-facing" title="English prompt" />
              <Field label="Question">
                <TextArea
                  defaultValue="Should public-sector algorithms always be explainable to the people affected by them?"
                  rows={6}
                />
              </Field>
              <Field label="Peer-scoring guidance">
                <TextArea
                  defaultValue="Score the clarity, relevance and reasoning of the opponent's answer—not whether you agree."
                  rows={3}
                />
              </Field>
              <Field label="Expected answer time">
                <TextInput defaultValue="60 seconds" />
              </Field>
              <Badge tone="positive">Localisation reviewed</Badge>
            </Card>
            <Card className="rtl-panel">
              <CardHeader subtitle="RTL · محتوى المشارك" title="السؤال العربي" />
              <Field label="السؤال">
                <TextArea
                  defaultValue="هل يجب أن تكون خوارزميات القطاع العام قابلة للتفسير دائمًا للأشخاص المتأثرين بها؟"
                  dir="rtl"
                  rows={6}
                />
              </Field>
              <Field label="إرشادات تقييم النظير">
                <TextArea
                  defaultValue="قيّم وضوح الإجابة وارتباطها بالموضوع ومنطقها، وليس مدى موافقتك عليها."
                  dir="rtl"
                  rows={3}
                />
              </Field>
              <Field label="وقت الإجابة المتوقع">
                <TextInput defaultValue="٦٠ ثانية" dir="rtl" />
              </Field>
              <Badge tone="positive">تمت مراجعة التكافؤ</Badge>
            </Card>
          </div>
          <Card>
            <CardHeader title="Metadata and boundaries" />
            <div className="form-grid form-grid--three">
              <Field label="Difficulty">
                <Select defaultValue="Balanced">
                  <option>Accessible</option>
                  <option>Balanced</option>
                  <option>Advanced</option>
                </Select>
              </Field>
              <Field label="Safety classification">
                <Select defaultValue="Standard">
                  <option>Standard</option>
                  <option>Advisory</option>
                  <option>Sensitive</option>
                </Select>
              </Field>
              <Field label="Content warning">
                <Select defaultValue="None">
                  <option>None</option>
                  <option>Contextual</option>
                </Select>
              </Field>
              <Field label="Tags">
                <TextInput defaultValue="algorithms, transparency, public policy" />
              </Field>
              <Field label="Competition memberships">
                <TextInput defaultValue="CMP-0018, CMP-0032" />
              </Field>
              <Field label="Exclusions">
                <TextInput defaultValue="None" />
              </Field>
            </div>
          </Card>
          <Card>
            <CardHeader
              action={<Switch checked={neutral} label="Neutral target" onChange={setNeutral} />}
              subtitle="Exactly 32 accessible values. Hidden weights are excluded from participant preview."
              title="Affinity target"
            />
            <div className="affinity-matrix affinity-matrix--compact">
              {affinityDimensions.slice(0, 16).map((dimension, index) => (
                <label className="affinity-item" key={dimension}>
                  <span>
                    {index + 1}. {dimension}
                  </span>
                  <input
                    disabled={neutral}
                    max="1"
                    min="-1"
                    step="0.1"
                    type="range"
                    defaultValue="0"
                  />
                  <output>0.0</output>
                </label>
              ))}
            </div>
            <button className="text-link" type="button">
              Show all 32 dimensions
            </button>
          </Card>
          <Card>
            <CardHeader title="Source & licence" />
            <div className="form-grid form-grid--two">
              <Field label="Source type">
                <Select defaultValue="Original editorial content">
                  <option>Original editorial content</option>
                  <option>Licensed source</option>
                  <option>Public-domain source</option>
                </Select>
              </Field>
              <Field label="Citation / reference">
                <TextInput defaultValue="Minduel editorial brief ED-2026-018" />
              </Field>
              <Field label="Ownership / licence">
                <TextInput defaultValue="Minduel original content" />
              </Field>
              <Field label="Translator / reviewer">
                <TextInput defaultValue="Layla Karim / Rana Saleh" />
              </Field>
            </div>
            <Field label="Change reason">
              <TextArea
                defaultValue="Clarified public-sector scope and aligned Arabic wording."
                rows={3}
              />
            </Field>
          </Card>
        </div>
        <aside className="editor-rail">
          <Card>
            <CardHeader title="Quality checklist" />
            <ul className="checklist">
              <li className="done">One clear meaning</li>
              <li className="done">No personal-data request</li>
              <li className="done">Bilingual equivalence</li>
              <li className="done">No prohibited content</li>
              <li className="done">Peer guidance is neutral</li>
              <li>Final independent approval</li>
            </ul>
          </Card>
          <Card>
            <CardHeader title="Participant preview" />
            <div className="question-preview">
              <span>Question 4 of 10</span>
              <h3>Should public-sector algorithms always be explainable?</h3>
              <p>60 seconds · opponent scores the answer</p>
            </div>
          </Card>
          <Card>
            <CardHeader title="Version controls" />
            <DetailList
              items={[
                {label: "Stable ID", value: id},
                {label: "Current active", value: "v2"},
                {label: "Editing", value: "v3 draft"},
                {
                  label: "Emergency state",
                  value: <StatusBadge tone="positive">Available</StatusBadge>,
                },
              ]}
            />
            <Button variant="outlined">Compare v2 ↔ v3</Button>
          </Card>
        </aside>
      </div>
      <Dialog
        confirmLabel="Suspend active version"
        danger
        description="This immediately prevents the active question version from being selected. Existing historical battles remain version-linked."
        onClose={() => {
          setSuspendOpen(false);
        }}
        onConfirm={() => {
          setSuspendOpen(false);
          notify(
            "Question suspended",
            `${id} v2 is no longer eligible for new battles.`,
            "critical",
          );
        }}
        open={suspendOpen}
        title="Emergency suspension"
      >
        <Field label="Reason code">
          <Select defaultValue="Safety review required">
            <option>Safety review required</option>
            <option>Licence issue</option>
            <option>Incorrect localisation</option>
          </Select>
        </Field>
        <Field label="Auditable reason">
          <TextArea rows={3} />
        </Field>
      </Dialog>
    </PageState>
  );
}

const assessmentItems = [
  {
    id: "ACP1-001",
    en: "I enjoy testing assumptions with evidence.",
    ar: "أستمتع باختبار الافتراضات بالأدلة.",
    labels: "Agree / Disagree",
    reverse: "No",
    pair: "ACP1-066",
    quality: "Strong",
    lifecycle: "Active",
    reviewer: "Approved",
  },
  {
    id: "ACP1-002",
    en: "I prefer familiar approaches over untested ones.",
    ar: "أفضل الأساليب المألوفة على الأساليب غير المجربة.",
    labels: "Agree / Disagree",
    reverse: "Yes",
    pair: "ACP1-071",
    quality: "Strong",
    lifecycle: "Active",
    reviewer: "Approved",
  },
  {
    id: "ACP1-003",
    en: "I find structured disagreement energising.",
    ar: "أجد الخلاف المنظم محفزًا.",
    labels: "Agree / Disagree",
    reverse: "No",
    pair: "ACP1-052",
    quality: "Review",
    lifecycle: "Draft",
    reviewer: "Arabic review",
  },
  {
    id: "ACP1-004",
    en: "I make decisions comfortably with incomplete information.",
    ar: "أتخذ القرارات براحة حتى مع نقص المعلومات.",
    labels: "Agree / Disagree",
    reverse: "No",
    pair: "—",
    quality: "Strong",
    lifecycle: "Active",
    reviewer: "Approved",
  },
] as const;

export function AssessmentPackPage() {
  const {notify, t} = useStudio();
  const [tab, setTab] = useState("Items");
  const [sheetOpen, setSheetOpen] = useState(false);
  const packStatus = acp1PackMeta.approvalState;
  const columns: readonly Column<(typeof assessmentItems)[number]>[] = [
    {key: "id", header: "Item ID", cell: (row) => <code>{row.id}</code>},
    {key: "en", header: "English wording", cell: (row) => row.en},
    {key: "ar", header: "Arabic wording", cell: (row) => <span dir="rtl">{row.ar}</span>},
    {key: "labels", header: "Answer labels", cell: (row) => row.labels},
    {
      key: "reverse",
      header: "Reverse",
      cell: (row) => <Badge tone={row.reverse === "Yes" ? "info" : "neutral"}>{row.reverse}</Badge>,
    },
    {key: "pair", header: "Consistency pair", cell: (row) => row.pair},
    {
      key: "quality",
      header: "Quality",
      cell: (row) => (
        <StatusBadge tone={row.quality === "Strong" ? "positive" : "warning"}>
          {row.quality}
        </StatusBadge>
      ),
    },
    {key: "lifecycle", header: "Lifecycle", cell: (row) => row.lifecycle},
    {key: "reviewer", header: "Reviewer", cell: (row) => row.reviewer},
  ];
  return (
    <PageState>
      <PageHeader
        actions={
          <>
            <Button
              onClick={() => {
                setSheetOpen(true);
              }}
              variant="outlined"
            >
              Validated import
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Review requested",
                  "The assessment pack is still blocked by pilot and fairness evidence.",
                  "warning",
                );
              }}
            >
              Request production review
            </Button>
          </>
        }
        description="A controlled 100-item binary affinity instrument. It is not a clinical or complete personality assessment."
        meta={
          <>
            <Badge>Hash {acp1PackMeta.contentHashShort}</Badge>
            <span data-testid="acp1-header-status">
              <StatusBadge tone={acp1StatusTone(packStatus)}>{packStatus}</StatusBadge>
            </span>
          </>
        }
        title={t("page.assessment")}
      />
      <section
        aria-label="ACP-1 approval lifecycle"
        className="acp1-status-banner"
        data-testid="acp1-status-banner"
      >
        <div className="acp1-status-banner__current">
          <span className="acp1-status-banner__label">Pack approval state</span>
          <span data-testid="acp1-current-status">
            <StatusBadge tone={acp1StatusTone(packStatus)}>{packStatus}</StatusBadge>
          </span>
          <strong className="acp1-status-banner__version">
            {acp1PackMeta.assessmentId} · {acp1PackMeta.version}
          </strong>
        </div>
        <ol className="acp1-status-strip" data-testid="acp1-status-strip">
          {ACP1_APPROVAL_STATES.map((state) => {
            const active = state === packStatus;
            return (
              <li
                aria-current={active ? "step" : undefined}
                className={
                  active ? "acp1-status-step acp1-status-step--active" : "acp1-status-step"
                }
                data-state={state}
                data-testid={`acp1-status-${state}`}
                key={state}
              >
                <StatusBadge tone={active ? acp1StatusTone(state) : "neutral"}>{state}</StatusBadge>
              </li>
            );
          })}
        </ol>
        <Banner
          title={
            packStatus === "PRODUCTION_APPROVED"
              ? "Production publication permitted"
              : "Production publication blocked"
          }
          tone={packStatus === "PRODUCTION_APPROVED" ? "positive" : "critical"}
        >
          Backend rejects ACP-1 catalogue activation unless the signed manifest state is
          PRODUCTION_APPROVED. Current state: <strong>{packStatus}</strong>
          {packStatus !== "PRODUCTION_APPROVED"
            ? " — CANDIDATE, PILOT and CALIBRATED are not sufficient for commercial matching."
            : " — two-person approval and immutable hashes are recorded."}
        </Banner>
      </section>
      <div className="stat-grid stat-grid--eight">
        <StatCard label="Items" tone="positive" value="100 / 100" />
        <StatCard label="Dimensions" tone="violet" value="32" />
        <StatCard label="EN completion" tone="positive" value="100%" />
        <StatCard label="AR completion" tone="warning" value="98%" />
        <StatCard label="Reverse keys" value="24" />
        <StatCard label="Consistency pairs" value="18" />
        <StatCard label="Validation evidence" tone="warning" value="6 / 10" />
        <StatCard
          label="Approval state"
          tone={packStatus === "PRODUCTION_APPROVED" ? "positive" : "critical"}
          value={packStatus}
        />
      </div>
      <Tabs
        active={tab}
        onChange={setTab}
        tabs={[
          "Items",
          "Weight matrix",
          "Localisation",
          "Quality evidence",
          "Golden vectors",
          "Versions",
        ]}
      />
      {tab === "Items" ? (
        <div className="dashboard-grid dashboard-grid--wide-left">
          <Card>
            <div className="list-toolbar list-toolbar--inside">
              <SearchField placeholder="Search item ID or wording" />
              <div className="chip-row">
                <Chip>Missing Arabic</Chip>
                <Chip>Weak quality</Chip>
                <Chip>Sensitive wording</Chip>
                <Chip>Changed weight</Chip>
              </div>
            </div>
            <DataTable columns={columns} rowKey={(row) => row.id} rows={assessmentItems} />
          </Card>
          <Card>
            <CardHeader title="Publication blockers" />
            <ul className="blocker-list">
              <li>
                <Badge tone="critical">Required</Badge>
                <span>Complete bilingual cognitive review</span>
              </li>
              <li>
                <Badge tone="critical">Required</Badge>
                <span>Approved participant pilot</span>
              </li>
              <li>
                <Badge tone="warning">Pending</Badge>
                <span>Reliability evidence</span>
              </li>
              <li>
                <Badge tone="warning">Pending</Badge>
                <span>Fairness and proxy analysis</span>
              </li>
              <li>
                <Badge tone="warning">Pending</Badge>
                <span>Predictive validation evidence</span>
              </li>
            </ul>
            <h3 className="section-label">Two-person approval</h3>
            <Timeline
              items={[
                {
                  title: "Assessment owner",
                  time: "Approved",
                  detail: "Dr. Sara Mansour",
                  tone: "positive",
                },
                {
                  title: "Independent validator",
                  time: "Pending",
                  detail: "Not assigned",
                  tone: "warning",
                },
              ]}
            />
          </Card>
        </div>
      ) : (
        <PlaceholderTab activeTab={tab} />
      )}
      <SideSheet
        onClose={() => {
          setSheetOpen(false);
        }}
        open={sheetOpen}
        subtitle="Schema validation occurs before any commit."
        title="Validated bulk import"
      >
        <Banner title="Preview only" tone="info">
          No records change until every schema, language, identifier and weight error is resolved.
        </Banner>
        <div className="upload-zone">
          <strong>Drop assessment JSON package</strong>
          <span>Accepted schema: assessment-pack.schema.json</span>
          <Button variant="outlined">Choose file</Button>
        </div>
        <DetailList
          items={[
            {label: "Schema version", value: "2"},
            {label: "Maximum items", value: "100"},
            {label: "Required languages", value: "English and Arabic"},
            {label: "Commit mode", value: "Atomic"},
          ]}
        />
      </SideSheet>
    </PageState>
  );
}

const reviewRows = [
  {
    type: "Competition",
    id: "CMP-0032:v2",
    title: "Cities of the future",
    author: "R. Saleh",
    languages: "EN + AR",
    risk: "Medium",
    submitted: "22 Jul 13:41",
    age: "4h 12m",
    assignment: "Unassigned",
  },
  {
    type: "Question",
    id: "Q-1064:v1",
    title: "Smart-city data ownership",
    author: "N. Haddad",
    languages: "EN",
    risk: "High",
    submitted: "22 Jul 11:08",
    age: "6h 45m",
    assignment: "Layla Karim",
  },
  {
    type: "Assessment item",
    id: "ACP1-003:v3",
    title: "Structured disagreement",
    author: "S. Mansour",
    languages: "AR",
    risk: "Medium",
    submitted: "21 Jul 16:12",
    age: "1d 1h",
    assignment: "A. Yusuf",
  },
] as const;

export function ContentReviewPage() {
  const {notify, t} = useStudio();
  const [selected, setSelected] = useState<(typeof reviewRows)[number]>(reviewRows[0]);
  const [decisionOpen, setDecisionOpen] = useState(false);
  const columns: readonly Column<(typeof reviewRows)[number]>[] = [
    {key: "type", header: "Type", cell: (row) => <Badge>{row.type}</Badge>},
    {
      key: "title",
      header: "Content",
      cell: (row) => (
        <div className="primary-cell">
          <strong>{row.title}</strong>
          <code>{row.id}</code>
        </div>
      ),
    },
    {key: "author", header: "Author", cell: (row) => row.author},
    {key: "languages", header: "Changed", cell: (row) => row.languages},
    {
      key: "risk",
      header: "Risk",
      cell: (row) => <Badge tone={row.risk === "High" ? "critical" : "warning"}>{row.risk}</Badge>,
    },
    {key: "submitted", header: "Submitted", cell: (row) => row.submitted},
    {key: "age", header: "Age", cell: (row) => row.age},
    {key: "assignment", header: "Assignment", cell: (row) => row.assignment},
  ];
  return (
    <PageState>
      <PageHeader
        description="Independent bilingual, safety, source and quality review with separation of duties."
        title={t("page.contentReview")}
      />
      <div className="stat-grid stat-grid--five">
        <StatCard label="New" tone="info" value="8" />
        <StatCard label="Due today" tone="warning" value="5" />
        <StatCard label="Overdue" tone="critical" value="2" />
        <StatCard label="High risk" tone="critical" value="3" />
        <StatCard label="Missing evidence" tone="warning" value="4" />
      </div>
      <div className="list-toolbar">
        <div className="chip-row">
          <Chip selected>All types</Chip>
          <Chip>Language</Chip>
          <Chip>Risk</Chip>
          <Chip>Author</Chip>
          <Chip>Age</Chip>
          <Chip>Required reviewer</Chip>
        </div>
        <SearchField placeholder="Search submission" />
      </div>
      <Card>
        <DataTable
          columns={columns}
          onRowClick={setSelected}
          rowKey={(row) => row.id}
          rows={reviewRows}
        />
      </Card>
      <div className="review-workspace">
        <Card>
          <CardHeader
            action={<Badge tone="warning">Diff from active v1</Badge>}
            subtitle={selected.id}
            title={selected.title}
          />
          <div className="diff-grid">
            <div>
              <h3>English change</h3>
              <p className="diff-removed">− Should cities collect data to improve services?</p>
              <p className="diff-added">
                + Who should own data created by public smart-city infrastructure?
              </p>
            </div>
            <div dir="rtl">
              <h3>التغيير العربي</h3>
              <p className="diff-removed">− هل ينبغي للمدن جمع البيانات لتحسين الخدمات؟</p>
              <p className="diff-added">
                + من يجب أن يمتلك البيانات الناتجة عن البنية التحتية للمدن الذكية؟
              </p>
            </div>
          </div>
          <Banner title="Question-pool impact" tone="warning">
            Approval raises the eligible Arabic pool from 27 to 28; the target remains 30.
          </Banner>
        </Card>
        <Card>
          <CardHeader
            subtitle="The current reviewer did not author this version."
            title="Structured review"
          />
          <ul className="checklist">
            <li className="done">Source and licence documented</li>
            <li className="done">Safety classification reviewed</li>
            <li className="done">Bilingual meaning equivalent</li>
            <li>Final wording has singular meaning</li>
            <li>Question-pool minimum remains satisfied</li>
          </ul>
          <Field label="Decision rationale">
            <TextArea
              placeholder="Record a specific, participant-safe review rationale…"
              rows={4}
            />
          </Field>
          <div className="button-grid">
            <Button
              onClick={() => {
                setDecisionOpen(true);
              }}
            >
              Approve
            </Button>
            <Button
              onClick={() => {
                notify(
                  "Changes requested",
                  "The author received a structured revision request.",
                  "warning",
                );
              }}
              variant="outlined"
            >
              Request changes
            </Button>
            <Button variant="danger">Reject</Button>
            <Button variant="text">Escalate</Button>
          </div>
        </Card>
      </div>
      <Dialog
        confirmLabel="Step up and approve"
        description="Approval will be bound to this exact submitted version. Later draft changes invalidate the decision."
        onClose={() => {
          setDecisionOpen(false);
        }}
        onConfirm={() => {
          setDecisionOpen(false);
          notify("Content approved", `${selected.id} passed independent review.`);
        }}
        open={decisionOpen}
        title="Approve submitted version"
      >
        <Banner title="Independent review confirmed" tone="positive">
          The current reviewer is not the author and has permission for this risk class.
        </Banner>
      </Dialog>
    </PageState>
  );
}
