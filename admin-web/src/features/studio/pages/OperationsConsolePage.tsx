import {useMemo, useState} from "react";
import {
  AdminApiError,
  operationDefinitions,
  type AdminOperationId,
  type InvokeOptions,
} from "../../../api/admin-generated";
import {
  Badge,
  Banner,
  Button,
  Card,
  CardHeader,
  Field,
  PageHeader,
  SearchField,
  Select,
  TextArea,
  TextInput,
} from "../../../components/Primitives";
import {
  canAccessOperation,
  consoleOperationIds,
  operationCategory,
  requiredPermission,
  stepUpOperations,
} from "../operationAccess";
import {useStudio} from "../StudioContext";

type JsonRecord = Record<string, unknown>;

function parseRecord(source: string, label: string): JsonRecord {
  const value: unknown = JSON.parse(source);
  if (typeof value !== "object" || value === null || Array.isArray(value)) {
    throw new Error(`${label} must be a JSON object.`);
  }
  return value as JsonRecord;
}

function stringRecord(value: JsonRecord, label: string): Record<string, string> {
  const result: Record<string, string> = {};
  for (const [key, item] of Object.entries(value)) {
    if (typeof item !== "string") throw new Error(`${label}.${key} must be a string.`);
    result[key] = item;
  }
  return result;
}

export function OperationsConsolePage() {
  const {api, notify, permissions, session} = useStudio();
  const permitted = useMemo(
    () => consoleOperationIds.filter((operation) => canAccessOperation(operation, permissions)),
    [permissions],
  );
  const [search, setSearch] = useState("");
  const [operation, setOperation] = useState<AdminOperationId>(
    permitted[0] ?? "listAdministratorSessions",
  );
  const [purpose, setPurpose] = useState("authorised administration operation");
  const [path, setPath] = useState("{}");
  const [query, setQuery] = useState("{}");
  const [headers, setHeaders] = useState("{}");
  const [body, setBody] = useState("{}");
  const [response, setResponse] = useState<unknown>(null);
  const [error, setError] = useState<unknown>(null);
  const [running, setRunning] = useState(false);

  const visible = permitted.filter((candidate) =>
    `${candidate} ${operationDefinitions[candidate].path} ${operationCategory(candidate)}`
      .toLowerCase()
      .includes(search.trim().toLowerCase()),
  );
  const selected = permitted.includes(operation) ? operation : (permitted[0] ?? operation);
  const definition = operationDefinitions[selected];
  const mutation = ["POST", "PUT", "PATCH"].includes(definition.method);
  const needsStepUp = stepUpOperations.has(selected);
  const stepUpReady = !needsStepUp || session?.stepUpSatisfied === true;
  const permission = requiredPermission(selected);

  async function execute() {
    setRunning(true);
    setError(null);
    try {
      const options: InvokeOptions = {
        purpose,
        path: stringRecord(parseRecord(path, "path"), "path"),
        query: parseRecord(query, "query") as Record<string, string | number | boolean | undefined>,
        headers: stringRecord(parseRecord(headers, "headers"), "headers"),
      };
      if (mutation) options.body = JSON.parse(body) as unknown;
      const value = await api.invoke(selected, options);
      setResponse(value ?? {status: "completed", responseBody: null});
      notify("Operation completed", `${selected} was accepted by the administration API.`);
    } catch (failure) {
      setError(failure);
    } finally {
      setRunning(false);
    }
  }

  const errorDetail =
    error instanceof AdminApiError
      ? `${error.problem.title} · ${error.problem.code} · correlation ${error.problem.correlationId}`
      : error instanceof Error
        ? error.message
        : "The operation could not be completed.";

  return (
    <>
      <PageHeader
        description="Execute every administration operation exposed by the versioned backend contract. Availability is derived from the permissions returned for this administrator session."
        eyebrow="Governed administration"
        meta={<Badge>{permitted.length} available operations</Badge>}
        title="Operations console"
      />

      <Card elevated>
        <CardHeader
          subtitle="Only operations authorised for the signed-in administrator are listed."
          title="Choose an operation"
        />
        <SearchField
          label="Search administration operations"
          onChange={(event) => {
            setSearch(event.target.value);
          }}
          placeholder="Search by operation or API path"
          value={search}
        />
        <Field label="Operation">
          <Select
            onChange={(event) => {
              setOperation(event.target.value as AdminOperationId);
              setResponse(null);
              setError(null);
            }}
            value={selected}
          >
            {visible.map((candidate) => (
              <option key={candidate} value={candidate}>
                {candidate} — {operationDefinitions[candidate].method}{" "}
                {operationDefinitions[candidate].path}
              </option>
            ))}
          </Select>
        </Field>
        <p className="correlation-row">
          {definition.method} {definition.path} · {operationCategory(selected)} · permission:{" "}
          {permission ?? "authenticated session"}
        </p>
      </Card>

      {needsStepUp && !stepUpReady ? (
        <Banner title="Step-up authentication required" tone="warning">
          Complete step-up authentication from the account menu before executing this high-risk
          operation.
        </Banner>
      ) : null}
      {error === null ? null : (
        <Banner title="Operation rejected" tone="critical">
          {errorDetail}
        </Banner>
      )}

      <Card>
        <CardHeader
          subtitle="Path, query and extension-header values are JSON objects. Only X-* extension headers are accepted."
          title="Request"
        />
        <div className="form-grid form-grid--two">
          <Field hint="Required for privileged audit evidence." label="Declared purpose">
            <TextInput
              maxLength={100}
              onChange={(event) => {
                setPurpose(event.target.value);
              }}
              required
              value={purpose}
            />
          </Field>
          <Field label="Path parameters (JSON)">
            <TextArea
              onChange={(event) => {
                setPath(event.target.value);
              }}
              rows={4}
              value={path}
            />
          </Field>
          <Field label="Query parameters (JSON)">
            <TextArea
              onChange={(event) => {
                setQuery(event.target.value);
              }}
              rows={4}
              value={query}
            />
          </Field>
          <Field label="Extension headers (JSON)">
            <TextArea
              onChange={(event) => {
                setHeaders(event.target.value);
              }}
              rows={4}
              value={headers}
            />
          </Field>
        </div>
        {mutation ? (
          <Field label="Request body (JSON)">
            <TextArea
              onChange={(event) => {
                setBody(event.target.value);
              }}
              rows={10}
              value={body}
            />
          </Field>
        ) : null}
        <Button
          disabled={running || purpose.trim() === "" || !stepUpReady}
          icon="play_arrow"
          onClick={() => void execute()}
        >
          {running ? "Executing…" : "Execute operation"}
        </Button>
      </Card>

      {response === null ? null : (
        <Card elevated>
          <CardHeader subtitle="Authoritative administration API response" title="Response" />
          <pre className="code-field">{JSON.stringify(response, null, 2)}</pre>
        </Card>
      )}
    </>
  );
}
