import {useMutation, useQuery, useQueryClient} from "@tanstack/react-query";
import {useMemo, useState} from "react";
import type {AdminOperationId, AdminResource, InvokeOptions} from "../../api/admin-generated";
import {
  Banner,
  Button,
  Card,
  CardHeader,
  Field,
  PageHeader,
  TextArea,
  TextInput,
} from "../../components/Primitives";
import {PageState} from "./PageState";
import {useAdminRepository} from "./adminRepository";
import {useStudio} from "./StudioContext";

type Data = unknown;

export interface MutationDefinition {
  readonly operation: AdminOperationId;
  readonly label: string;
  readonly path?: Record<string, string>;
  readonly initialBody: Record<string, unknown>;
}

export function AuthoritativeResourcePage({
  queryKey,
  title,
  description,
  purpose,
  query,
  mutation,
}: {
  readonly queryKey: readonly unknown[];
  readonly title: string;
  readonly description: string;
  readonly purpose: string;
  readonly query: (purpose: string) => Promise<Data>;
  readonly mutation?: MutationDefinition;
}) {
  const repository = useAdminRepository();
  const queryClient = useQueryClient();
  const {notify} = useStudio();
  const [declaredPurpose, setDeclaredPurpose] = useState(purpose);
  const [body, setBody] = useState(() => JSON.stringify(mutation?.initialBody ?? {}, null, 2));
  const [pathParameters, setPathParameters] = useState(() =>
    JSON.stringify(mutation?.path ?? {}, null, 2),
  );
  const usesExpectedVersion = mutation !== undefined && "expectedVersion" in mutation.initialBody;
  const result = useQuery({
    queryKey: [...queryKey, declaredPurpose],
    queryFn: () => query(declaredPurpose),
    enabled: declaredPurpose.trim() !== "",
  });
  const command = useMutation({
    mutationFn: async () => {
      if (mutation === undefined) return;
      let parsed = JSON.parse(body) as unknown;
      if (
        usesExpectedVersion &&
        typeof parsed === "object" &&
        parsed !== null &&
        !Array.isArray(result.data) &&
        typeof result.data === "object" &&
        result.data !== null
      ) {
        const resource = result.data as AdminResource;
        const authoritativeVersion = resource.lockVersion ?? resource.version;
        if (typeof authoritativeVersion === "number") {
          parsed = {...parsed, expectedVersion: authoritativeVersion};
        }
      }
      const options: InvokeOptions = {purpose: declaredPurpose, body: parsed};
      if (mutation.path !== undefined)
        options.path = JSON.parse(pathParameters) as Record<string, string>;
      await repository.command(mutation.operation, options);
    },
    onSuccess: async () => {
      notify(
        "Authoritative mutation accepted",
        "The server validated, persisted, versioned and audited the command.",
      );
      await queryClient.invalidateQueries({queryKey});
    },
  });
  const rows = useMemo<AdminResource[]>(() => {
    const values =
      result.data === undefined ? [] : Array.isArray(result.data) ? result.data : [result.data];
    return values.map((value) =>
      typeof value === "object" && value !== null ? (value as AdminResource) : {value},
    );
  }, [result.data]);

  return (
    <>
      <PageHeader
        actions={
          <Button
            disabled={result.isFetching}
            icon="refresh"
            onClick={() => void result.refetch()}
            variant="outlined"
          >
            Refresh
          </Button>
        }
        description={description}
        meta={<span>Source: authoritative local admin API</span>}
        title={title}
      />
      <Card>
        <Field hint="Required for privileged-read audit records." label="Declared access purpose">
          <TextInput
            maxLength={100}
            onChange={(event) => {
              setDeclaredPurpose(event.target.value);
            }}
            value={declaredPurpose}
          />
        </Field>
      </Card>
      <PageState
        empty={result.isSuccess && rows.length === 0}
        error={result.error ?? command.error}
        loading={result.isLoading}
        retry={() => void result.refetch()}
      >
        <Card>
          <CardHeader
            subtitle={`${rows.length} authoritative record${rows.length === 1 ? "" : "s"}`}
            title="Current data"
          />
          <div className="table-scroll">
            <table className="data-table">
              <caption className="sr-only">{title}</caption>
              <thead>
                <tr>
                  <th>Record</th>
                  <th>Authoritative projection</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row, index) => (
                  <tr key={String(row.id ?? index)}>
                    <td>
                      <strong>{String(row.id ?? index + 1)}</strong>
                    </td>
                    <td>
                      <pre>{JSON.stringify(row, null, 2)}</pre>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </Card>
      </PageState>
      {mutation === undefined ? null : (
        <Card>
          <CardHeader
            subtitle="Payload is validated by the versioned admin contract; optimistic-version conflicts render as stale state."
            title={mutation.label}
          />
          {mutation.path === undefined ? null : (
            <Field label="Path parameters (JSON)">
              <TextArea
                onChange={(event) => {
                  setPathParameters(event.target.value);
                }}
                rows={4}
                value={pathParameters}
              />
            </Field>
          )}
          <Field label="Command payload (JSON)">
            <TextArea
              onChange={(event) => {
                setBody(event.target.value);
              }}
              rows={10}
              value={body}
            />
          </Field>
          {command.error === null ? null : (
            <Banner title="Mutation rejected" tone="warning">
              Review the authoritative error state above.
            </Banner>
          )}
          <Button
            disabled={command.isPending || declaredPurpose.trim() === ""}
            onClick={() => {
              command.mutate();
            }}
          >
            {command.isPending ? "Submitting…" : mutation.label}
          </Button>
        </Card>
      )}
    </>
  );
}
