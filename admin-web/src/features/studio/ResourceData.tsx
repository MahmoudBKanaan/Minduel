import {textValue} from "./resourceModel";
import {useId, useState} from "react";
import {Link} from "react-router";
import {
  Badge,
  Button,
  DataTable,
  IconButton,
  SearchField,
  Select,
} from "../../components/Primitives";
import {useStudio} from "./StudioContext";
import {
  affinityDimensions,
  columnSets,
  decoded,
  humanize,
  record,
  recordName,
  resourceLink,
  rowsOf,
  type RecordData,
} from "./resourceModel";

export function DataValue({value, name = ""}: {readonly value: unknown; readonly name?: string}) {
  const {locale} = useStudio();
  const parsed = decoded(value);
  if (parsed == null || parsed === "")
    return <span className="data-muted">{locale === "ar" ? "غير محدد" : "Not specified"}</span>;
  if (typeof parsed === "boolean")
    return (
      <Badge tone={parsed ? "positive" : "neutral"}>
        {parsed ? (locale === "ar" ? "نعم" : "Yes") : locale === "ar" ? "لا" : "No"}
      </Badge>
    );
  if (Array.isArray(parsed)) {
    if (parsed.length === 0)
      return <span className="data-muted">{locale === "ar" ? "لا يوجد" : "None"}</span>;
    if (parsed.length === 32 && parsed.every((item) => typeof item === "number"))
      return (
        <div className="affinity-grid">
          {parsed.map((item: number, index) => (
            <div className="affinity-item" key={affinityDimensions[index]}>
              <span>{affinityDimensions[index]}</span>
              <meter min={-1} max={1} value={item} aria-label={affinityDimensions[index]} />
              <strong>{item.toLocaleString(locale, {maximumFractionDigits: 3})}</strong>
            </div>
          ))}
        </div>
      );
    return (
      <ul className="resource-list">
        {parsed.map((item: unknown, index) => (
          <li key={index}>
            <DataValue value={item} name={name} />
          </li>
        ))}
      </ul>
    );
  }
  if (typeof parsed === "object") return <RecordDetails data={record(parsed)} />;
  if (typeof parsed === "number") return <span>{parsed.toLocaleString(locale)}</span>;
  const text = textValue(parsed);
  if (/^\d{4}-\d{2}-\d{2}T/.test(text) && !Number.isNaN(Date.parse(text)))
    return <time dateTime={text}>{new Date(text).toLocaleString(locale)}</time>;
  if (name === "language")
    return <span>{text === "ar" ? "العربية" : text === "en" ? "English" : text}</span>;
  if (/status|state|lifecycle|severity|priority|outcome/i.test(name)) {
    const tone = /FAILED|CRITICAL|BANNED|REJECTED|DEGRADED/.test(text)
      ? "critical"
      : /ACTIVE|COMPLETED|PASSED|HEALTHY|APPROVED|VERIFIED/.test(text)
        ? "positive"
        : /PENDING|REVIEW|HIGH|REQUESTED/.test(text)
          ? "warning"
          : "neutral";
    return <Badge tone={tone}>{humanize(text)}</Badge>;
  }
  return (
    <span className="data-text" dir="auto">
      {/^[A-Z][A-Z_]+$/.test(text) ? humanize(text) : text}
    </span>
  );
}

const collapsedOperationsSections = new Set([
  "health",
  "queues",
  "media",
  "retention",
  "releaseEvidence",
]);

function ResourceDetail({
  name,
  value,
  collapsible,
}: {
  readonly name: string;
  readonly value: unknown;
  readonly collapsible: boolean;
}) {
  const [expanded, setExpanded] = useState(!collapsible);
  const contentId = useId();
  const {locale} = useStudio();
  const label = humanize(name);
  const action = expanded
    ? locale === "ar"
      ? "طي"
      : "Collapse"
    : locale === "ar"
      ? "توسيع"
      : "Expand";

  return (
    <div className={`resource-detail${collapsible ? " resource-detail--collapsible" : ""}`}>
      <dt className="resource-detail__header">
        <span>{label}</span>
        {collapsible && (
          <IconButton
            aria-controls={contentId}
            aria-expanded={expanded}
            className={`resource-detail__toggle${expanded ? " resource-detail__toggle--expanded" : ""}`}
            icon="chevron"
            label={`${action} ${label}`}
            onClick={() => {
              setExpanded((current) => !current);
            }}
          />
        )}
      </dt>
      <dd id={contentId} hidden={collapsible && !expanded}>
        <DataValue value={value} name={name} />
      </dd>
    </div>
  );
}

export function RecordDetails({
  data,
  className,
}: {
  readonly data: RecordData;
  readonly className?: string | undefined;
}) {
  const operationsRoot = className?.split(" ").includes("resource-details--operations") === true;
  return (
    <dl className={["resource-details", className].filter(Boolean).join(" ")}>
      {Object.entries(data).map(([key, value]) => (
        <ResourceDetail
          collapsible={operationsRoot && collapsedOperationsSections.has(key)}
          key={key}
          name={key}
          value={value}
        />
      ))}
    </dl>
  );
}

export function ResourceData({
  data,
  area = "",
  onSelect,
  selectedId,
}: {
  readonly data: unknown;
  readonly area?: string;
  readonly onSelect?: (row: RecordData) => void;
  readonly selectedId?: string;
}) {
  const [search, setSearch] = useState("");
  const [status, setStatus] = useState("");
  const {locale} = useStudio();
  if (!Array.isArray(data))
    return (
      <RecordDetails
        data={record(data)}
        className={area === "operations" ? "resource-details--operations" : undefined}
      />
    );
  const rows = rowsOf(data);
  const statusOf = (row: RecordData) => textValue(row.lifecycle ?? row.status ?? row.state ?? "");
  const statuses = [...new Set(rows.map(statusOf).filter(Boolean))];
  const filtered = rows.filter(
    (row) =>
      (!status || statusOf(row) === status) &&
      (!search ||
        Object.values(row).some(
          (value) =>
            typeof value === "string" && value.toLowerCase().includes(search.toLowerCase()),
        )),
  );
  const keys = (
    columnSets[area] ?? [...new Set(rows.flatMap((row) => Object.keys(row)))].slice(0, 6)
  ).filter((key) => rows.some((row) => key in row));
  return (
    <>
      <div className="resource-toolbar">
        <SearchField
          label={locale === "ar" ? "البحث في السجلات" : "Search records"}
          value={search}
          onChange={(event) => {
            setSearch(event.target.value);
          }}
        />
        {statuses.length > 0 && (
          <Select
            aria-label="Filter by status"
            value={status}
            onChange={(event) => {
              setStatus(event.target.value);
            }}
          >
            <option value="">{locale === "ar" ? "جميع الحالات" : "All statuses"}</option>
            {statuses.map((item) => (
              <option key={item} value={item}>
                {humanize(item)}
              </option>
            ))}
          </Select>
        )}
        <span>
          {filtered.length} / {rows.length}
        </span>
      </div>
      {filtered.length === 0 ? (
        <p role="status">{locale === "ar" ? "لا توجد سجلات مطابقة." : "No matching records."}</p>
      ) : (
        <DataTable
          caption="Records"
          rows={filtered}
          rowKey={(row) => textValue(row.id ?? row.key ?? row.switchName ?? recordName(row))}
          columns={[
            ...keys.map((key) => ({
              key,
              header: humanize(key),
              cell: (row: RecordData) => <DataValue value={row[key]} name={key} />,
            })),
            {
              key: "actions",
              header: locale === "ar" ? "الإجراءات" : "Actions",
              cell: (row: RecordData) => {
                const link = resourceLink(row, area);
                return (
                  <div className="resource-actions">
                    {link && (
                      <Link className="button button--text" to={link}>
                        {locale === "ar" ? "فتح" : "Open"}
                      </Link>
                    )}
                    {onSelect && (
                      <Button
                        variant="outlined"
                        aria-label={`View ${recordName(row)}`}
                        aria-pressed={selectedId === textValue(row.id ?? row.key ?? row.switchName)}
                        onClick={() => {
                          onSelect(row);
                        }}
                      >
                        {locale === "ar" ? "التفاصيل والإجراءات" : "Details & actions"}
                      </Button>
                    )}
                  </div>
                );
              },
            },
          ]}
        />
      )}
    </>
  );
}
