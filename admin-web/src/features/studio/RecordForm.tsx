import {textValue} from "./resourceModel";
import {useState} from "react";
import {Link} from "react-router";
import {useMutation} from "@tanstack/react-query";
import type {AdminOperationId, InvokeOptions} from "../../api/admin-generated";
import {
  Banner,
  Button,
  Card,
  CardHeader,
  Field,
  Select,
  TextArea,
  TextInput,
} from "../../components/Primitives";
import {useStudio} from "./StudioContext";
import {useAdminRepository} from "./adminRepository";
import {canAccessOperation, stepUpOperations} from "./operationAccess";
import {
  affinityDimensions,
  decoded,
  humanize,
  localDateTime,
  record,
  recordName,
  rowsOf,
  versionOf,
  type RecordData,
} from "./resourceModel";
import {PageState} from "./PageState";

export interface MutationDefinition {
  readonly operation: AdminOperationId;
  readonly label: string;
  readonly initialBody: RecordData;
  readonly path?: Record<string, string> | ((row: RecordData) => Record<string, string>);
  readonly selection?: boolean;
  readonly childCollection?: string;
  readonly childAvailable?: (row: RecordData) => boolean;
  readonly prefill?: boolean;
  readonly pathFields?: readonly string[];
  readonly available?: (row: RecordData) => boolean;
}
const options: Record<string, readonly string[]> = {
  language: ["en", "ar"],
  priority: ["LOW", "MEDIUM", "HIGH", "CRITICAL"],
  determination: ["SUBSTANTIATED", "UNSUBSTANTIATED", "INCONCLUSIVE"],
  decision: ["UPHOLD", "MODIFY", "OVERTURN"],
  actionType: ["INFORMATION", "WARNING", "RESTRICTION", "SUSPENSION", "PERMANENT_BAN"],
  operation: ["DELETE", "EXPORT", "ANONYMISE", "CONFIRM"],
  state: ["OPEN", "TRIAGED", "IN_REVIEW", "ACTIONED", "APPEALED", "CLOSED"],
  environment: ["LOCAL"],
};
function choices(operation: AdminOperationId, key: string): readonly string[] | undefined {
  if (key === "decision" && operation === "recordAccessReviewDecision")
    return ["RETAIN", "REVOKE", "MODIFY"];
  if (key === "actionType" && operation === "issueModerationSanction")
    return ["RESTRICTION", "SUSPENSION", "PERMANENT_BAN"];
  if (key === "status") {
    if (operation === "updatePrivacyIdentityVerification")
      return ["NOT_STARTED", "PENDING", "VERIFIED", "FAILED", "EXPIRED"];
    if (operation === "submitReleaseEvidence") return ["COLLECTED", "PASSED", "FAILED", "WAIVED"];
    return ["REQUESTED", "PROCESSING", "COMPLETED", "FAILED"];
  }
  if (key === "type" && operation === "createPrivacyRequestException")
    return [
      "LEGAL_HOLD",
      "IDENTITY_VERIFICATION",
      "PROCESSOR_FAILURE",
      "STATUTORY_EXCEPTION",
      "MANUAL_REVIEW",
    ];
  return options[key];
}
function seeded(template: RecordData, source: RecordData): RecordData {
  return Object.fromEntries(
    Object.entries(template).map(([key, fallback]) => {
      if (key === "changeReason") return [key, ""];
      if (key === "expectedVersion") return [key, versionOf(source)];
      if (key === "expectedPolicyVersion") return [key, textValue(source.version)];
      if (key === "localization")
        return [
          key,
          seeded(
            record(fallback),
            Object.keys(record(source.localization)).length ? record(source.localization) : source,
          ),
        ];
      const candidate =
        key === "values"
          ? (source.vector ?? source.affinityTarget)
          : key === "value"
            ? (source.valueJson ?? source.value)
            : source[key];
      return [
        key,
        candidate === undefined || (candidate === null && Array.isArray(fallback))
          ? fallback
          : decoded(candidate),
      ];
    }),
  );
}

export function FormFields({
  value,
  onChange,
  operation,
  context = {},
}: {
  readonly context?: RecordData;
  readonly value: RecordData;
  readonly onChange: (value: RecordData) => void;
  readonly operation: AdminOperationId;
}) {
  return (
    <div className="form-grid form-grid--two">
      {Object.entries(value)
        .filter(
          ([key]) =>
            key !== "expectedVersion" &&
            key !== "expectedPolicyVersion" &&
            !(
              (key === "values" || key === "affinityTarget") &&
              (value.neutral === true || value.neutralTarget === true)
            ),
        )
        .map(([key, item]) => {
          const label = humanize(key);
          const update = (next: unknown) => {
            onChange({...value, [key]: next});
          };
          const selectOptions = choices(operation, key);
          const exportCompletion =
            operation === "completePrivacyRequest" && context.type === "EXPORT";
          const timedAction = ["RESTRICTION", "SUSPENSION"].includes(textValue(value.actionType));
          const optional =
            !(
              (key === "endsAt" && timedAction) ||
              (["exportObjectKey", "expiresAt"].includes(key) && exportCompletion)
            ) &&
            ([
              "assignedTo",
              "dueAt",
              "startsAt",
              "endsAt",
              "exportObjectKey",
              "sourceObjectId",
              "method",
              "explanation",
              "evidenceRef",
            ].includes(key) ||
              (key === "expiresAt" && operation === "completePrivacyRequest"));
          const longText =
            /body|description|wording|explanation|summary|reason|statement|guidance|resolution/i.test(
              key,
            );
          if (Array.isArray(item)) {
            if (item.length === 32 && item.every((v) => typeof v === "number"))
              return (
                <fieldset className="form-section" key={key}>
                  <legend>{label}</legend>
                  <p>Affinity preferences from −1 to 1.</p>
                  <div className="affinity-grid">
                    {item.map((number: number, index) => (
                      <Field
                        key={affinityDimensions[index]}
                        label={affinityDimensions[index] ?? "Dimension"}
                      >
                        <TextInput
                          type="number"
                          min={-1}
                          max={1}
                          step="0.000001"
                          required
                          value={number}
                          onChange={(event) => {
                            update(
                              item.map((v: unknown, i) =>
                                i === index ? Number(event.target.value) : v,
                              ),
                            );
                          }}
                        />
                      </Field>
                    ))}
                  </div>
                </fieldset>
              );
            return (
              <Field key={key} label={label} hint="One entry per line.">
                <TextArea
                  rows={3}
                  required={key === "scope"}
                  value={item.map(textValue).join("\n")}
                  onChange={(event) => {
                    update(event.target.value.split("\n"));
                  }}
                />
              </Field>
            );
          }
          if (typeof item === "object" && item !== null) {
            const nested = record(item);
            if (key === "value" && "type" in nested)
              return (
                <fieldset className="form-section" key={key}>
                  <legend>Setting value</legend>
                  <Field label="Value type">
                    <Select
                      value={textValue(nested.type)}
                      onChange={(event) => {
                        const type = event.target.value;
                        update({
                          ...nested,
                          type,
                          value:
                            type === "BOOLEAN"
                              ? false
                              : type === "INTEGER" || type === "DECIMAL"
                                ? 0
                                : type === "STRING_LIST"
                                  ? []
                                  : "",
                        });
                      }}
                    >
                      {["BOOLEAN", "INTEGER", "DECIMAL", "STRING", "DURATION", "STRING_LIST"].map(
                        (type) => (
                          <option key={type} value={type}>
                            {humanize(type)}
                          </option>
                        ),
                      )}
                    </Select>
                  </Field>
                  <FormFields
                    operation={operation}
                    value={Object.fromEntries(
                      Object.entries(nested).filter(([name]) => name !== "type"),
                    )}
                    onChange={(next) => {
                      update({...nested, ...next});
                    }}
                  />
                </fieldset>
              );
            return (
              <fieldset className="form-section" key={key}>
                <legend>{label}</legend>
                {Object.keys(nested).length ? (
                  <FormFields operation={operation} value={nested} onChange={update} />
                ) : (
                  <p>No additional fields required.</p>
                )}
              </fieldset>
            );
          }
          if (typeof item === "boolean")
            return (
              <Field key={key} label={label}>
                <Select
                  value={item ? "true" : "false"}
                  onChange={(event) => {
                    update(event.target.value === "true");
                  }}
                >
                  <option value="true">Yes</option>
                  <option value="false">No</option>
                </Select>
              </Field>
            );
          if (selectOptions)
            return (
              <Field key={key} label={label}>
                <Select
                  required
                  value={textValue(item ?? "")}
                  onChange={(event) => {
                    update(event.target.value);
                  }}
                >
                  {!selectOptions.includes(textValue(item ?? "")) && (
                    <option value={textValue(item ?? "")}>{textValue(item ?? "Choose…")}</option>
                  )}
                  {selectOptions.map((choice) => (
                    <option key={choice} value={choice}>
                      {key === "language"
                        ? choice === "ar"
                          ? "العربية"
                          : "English"
                        : humanize(choice)}
                    </option>
                  ))}
                </Select>
              </Field>
            );
          const date = key.endsWith("At");
          return (
            <Field key={key} label={label} {...(optional ? {hint: "Optional"} : {})}>
              {longText ? (
                <TextArea
                  rows={/body/i.test(key) ? 14 : 3}
                  required={!optional}
                  maxLength={/body/i.test(key) ? 50000 : key === "changeReason" ? 500 : 5000}
                  value={textValue(item ?? "")}
                  onChange={(event) => {
                    update(event.target.value);
                  }}
                />
              ) : (
                <TextInput
                  required={!optional}
                  type={date ? "datetime-local" : typeof item === "number" ? "number" : "text"}
                  min={key === "durationMinutes" || key === "schemaVersion" ? 1 : undefined}
                  step={typeof item === "number" ? "any" : undefined}
                  value={
                    date
                      ? typeof item === "string" && item
                        ? localDateTime(item)
                        : ""
                      : textValue(item ?? "")
                  }
                  onChange={(event) => {
                    update(
                      date
                        ? event.target.value
                          ? new Date(event.target.value).toISOString()
                          : null
                        : typeof item === "number"
                          ? Number(event.target.value)
                          : event.target.value || (optional ? null : ""),
                    );
                  }}
                />
              )}
            </Field>
          );
        })}
    </div>
  );
}
function clean(value: unknown): unknown {
  if (Array.isArray(value)) return value.map(clean).filter((item) => item !== "");
  if (typeof value === "object" && value !== null)
    return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, clean(item)]));
  return typeof value === "string" ? value.trim() : value;
}
function CommandEditor({
  definition,
  source,
  parent,
  purpose,
  onSaved,
  onCancel,
}: {
  readonly definition: MutationDefinition;
  readonly source: RecordData;
  readonly parent: RecordData;
  readonly purpose: string;
  readonly onSaved: (result: unknown) => Promise<void>;
  readonly onCancel: () => void;
}) {
  const repository = useAdminRepository();
  const {notify, session} = useStudio();
  const [body, setBody] = useState(() =>
    definition.prefill === false
      ? {
          ...definition.initialBody,
          ...("expectedVersion" in definition.initialBody
            ? {expectedVersion: versionOf(source)}
            : {}),
        }
      : seeded(definition.initialBody, source),
  );
  const stepUpReady =
    !stepUpOperations.has(definition.operation) || session?.stepUpSatisfied === true;
  const command = useMutation({
    mutationFn: async () => {
      const submittedBody = {...body};
      if (body.neutralTarget === true) submittedBody.affinityTarget = null;
      if (body.neutral === true) submittedBody.values = null;
      const path =
        typeof definition.path === "function" ? definition.path(parent) : definition.path;
      const request: InvokeOptions = {
        purpose,
        body: clean(
          Object.fromEntries(
            Object.entries(submittedBody).filter(([key]) => !definition.pathFields?.includes(key)),
          ),
        ),
      };
      if (path || definition.pathFields)
        request.path = {
          ...path,
          ...Object.fromEntries(
            (definition.pathFields ?? []).map((key) => [key, textValue(body[key])]),
          ),
          ...(definition.childCollection ? {childResourceId: textValue(source.id)} : {}),
        };
      return repository.command(definition.operation, request);
    },
    onSuccess: async (result) => {
      notify("Changes saved", "Your changes have been saved and recorded in the audit history.");
      await onSaved(result);
      onCancel();
    },
  });
  return (
    <form
      onSubmit={(event) => {
        event.preventDefault();
        if (stepUpReady) command.mutate();
      }}
    >
      <FormFields
        value={body}
        onChange={setBody}
        operation={definition.operation}
        context={parent}
      />
      {!stepUpReady && (
        <Banner title="Verify your identity to continue" tone="warning">
          <Link to="/mfa">Complete security verification</Link> before saving this change.
        </Banner>
      )}
      {command.error && <PageState error={command.error} />}
      <div className="resource-actions">
        <Button type="submit" disabled={command.isPending || !stepUpReady || !purpose.trim()}>
          {command.isPending ? "Saving…" : definition.label}
        </Button>
        <Button variant="text" onClick={onCancel} disabled={command.isPending}>
          Cancel
        </Button>
      </div>
    </form>
  );
}
export function RecordActions({
  definitions,
  data = {},
  purpose,
  onSaved,
  activeOperation: controlledActiveOperation,
  onActiveOperationChange,
  showActionButtons = true,
  title = "Available actions",
}: {
  readonly definitions: readonly MutationDefinition[];
  readonly data?: RecordData;
  readonly purpose: string;
  readonly onSaved: (result: unknown) => Promise<void>;
  readonly activeOperation?: AdminOperationId | null;
  readonly onActiveOperationChange?: (operation: AdminOperationId | null) => void;
  readonly showActionButtons?: boolean;
  readonly title?: string;
}) {
  const {permissions} = useStudio();
  const [localActiveOperation, setLocalActiveOperation] = useState<AdminOperationId | null>(null);
  const [childId, setChildId] = useState("");
  const activeOperation = controlledActiveOperation ?? localActiveOperation;
  const setActiveOperation = (operation: AdminOperationId | null) => {
    setLocalActiveOperation(operation);
    onActiveOperationChange?.(operation);
  };
  const allowed = definitions.filter(
    (item) =>
      canAccessOperation(item.operation, permissions) &&
      (!item.selection ||
        data.id !== undefined ||
        data.key !== undefined ||
        data.switchName !== undefined) &&
      (!item.available || item.available(data)),
  );
  const active = allowed.find((item) => item.operation === activeOperation);
  const children = active?.childCollection
    ? rowsOf(data[active.childCollection]).filter(
        (row) => !active.childAvailable || active.childAvailable(row),
      )
    : [];
  const child = children.find((item) => item.id === childId);
  if (!allowed.length) return null;
  return (
    <Card>
      <CardHeader title={title} />
      {showActionButtons && (
        <div className="resource-actions">
          {allowed.map((item) => (
            <Button
              key={item.operation}
              variant="outlined"
              onClick={() => {
                setActiveOperation(item.operation);
                setChildId("");
              }}
            >
              {item.label}
            </Button>
          ))}
        </div>
      )}
      {active && (
        <section className="command-editor">
          <h3>{active.label}</h3>
          {active.childCollection && (
            <Field label={humanize(active.childCollection)}>
              <Select
                value={childId}
                onChange={(event) => {
                  setChildId(event.target.value);
                }}
              >
                <option value="">Choose a record…</option>
                {children.map((item) => (
                  <option key={textValue(item.id)} value={textValue(item.id)}>
                    {recordName(item)} · {humanize(textValue(item.status ?? ""))}
                  </option>
                ))}
              </Select>
            </Field>
          )}
          {(!active.childCollection || child) && (
            <CommandEditor
              key={`${active.operation}:${textValue(child?.id ?? data.id ?? data.key ?? data.switchName ?? "new")}:${textValue(versionOf(child ?? data))}`}
              definition={active}
              source={child ?? data}
              parent={data}
              purpose={purpose}
              onSaved={onSaved}
              onCancel={() => {
                setActiveOperation(null);
              }}
            />
          )}
        </section>
      )}
    </Card>
  );
}
