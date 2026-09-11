import {textValue} from "./resourceModel";
import {useQuery, useQueryClient} from "@tanstack/react-query";
import {useState, type ReactNode} from "react";
import {Button, Card, CardHeader, PageHeader} from "../../components/Primitives";
import {PageState} from "./PageState";
import {RecordActions, type MutationDefinition} from "./RecordForm";
import {RecordDetails, ResourceData} from "./ResourceData";
import {record, recordName, rowsOf, type RecordData} from "./resourceModel";
import {canAccessOperation} from "./operationAccess";
import {useStudio} from "./StudioContext";

export type {MutationDefinition} from "./RecordForm";
export function AuthoritativeResourcePage({
  queryKey,
  title,
  description,
  purpose,
  query,
  mutation,
  mutations = [],
  headerMutation,
  area = "",
  children,
  onSaved,
}: {
  readonly queryKey: readonly unknown[];
  readonly title: string;
  readonly description: string;
  readonly purpose: string;
  readonly query: (purpose: string) => Promise<unknown>;
  readonly mutation?: MutationDefinition;
  readonly mutations?: readonly MutationDefinition[];
  readonly headerMutation?: MutationDefinition;
  readonly area?: string;
  readonly children?: ReactNode;
  readonly onSaved?: (result: unknown) => void;
}) {
  const {permissions} = useStudio();
  const queryClient = useQueryClient();
  const [selectedId, setSelectedId] = useState("");
  const [headerOperation, setHeaderOperation] = useState<MutationDefinition["operation"] | null>(
    null,
  );
  const result = useQuery({
    queryKey: [...queryKey, purpose],
    queryFn: () => query(purpose),
    enabled: purpose.trim() !== "",
    refetchOnWindowFocus: false,
  });
  const collection = Array.isArray(result.data);
  const rows = rowsOf(result.data);
  const idOf = (row: RecordData) => textValue(row.id ?? row.key ?? row.switchName);
  const selected = collection ? rows.find((row) => idOf(row) === selectedId) : record(result.data);
  const definitions = mutation ? [mutation, ...mutations] : mutations;
  const allowedHeaderMutation =
    headerMutation && canAccessOperation(headerMutation.operation, permissions)
      ? headerMutation
      : undefined;
  const saved = async (value: unknown) => {
    await queryClient.invalidateQueries();
    onSaved?.(value);
  };
  return (
    <>
      <PageHeader
        title={title}
        description={description}
        actions={
          <>
            {allowedHeaderMutation && (
              <Button
                onClick={() => {
                  setHeaderOperation(allowedHeaderMutation.operation);
                }}
              >
                {allowedHeaderMutation.label}
              </Button>
            )}
            <Button
              disabled={result.isFetching}
              icon="refresh"
              variant="outlined"
              onClick={() => void result.refetch()}
            >
              Refresh
            </Button>
          </>
        }
      />
      {children}
      <PageState
        loading={result.isLoading}
        error={result.error}
        empty={result.isSuccess && rows.length === 0}
        emptyDescription="No records have been created for this page yet."
        retry={() => void result.refetch()}
      >
        <Card>
          <ResourceData
            data={result.data}
            area={area}
            selectedId={selectedId}
            {...(collection
              ? {
                  onSelect: (row: RecordData) => {
                    setSelectedId(idOf(row));
                  },
                }
              : {})}
          />
        </Card>
        {collection && selected && (
          <Card>
            <CardHeader
              title={recordName(selected)}
              action={
                <Button
                  variant="text"
                  onClick={() => {
                    setSelectedId("");
                  }}
                >
                  Close details
                </Button>
              }
            />
            <RecordDetails data={selected} />
          </Card>
        )}
      </PageState>
      {allowedHeaderMutation && headerOperation && (
        <RecordActions
          definitions={[allowedHeaderMutation]}
          data={{}}
          purpose={purpose}
          onSaved={saved}
          activeOperation={headerOperation}
          onActiveOperationChange={setHeaderOperation}
          showActionButtons={false}
          title={allowedHeaderMutation.label}
        />
      )}
      {result.isSuccess && (
        <RecordActions
          key={textValue(selectedId || queryKey.join("/"))}
          definitions={definitions}
          data={selected ?? {}}
          purpose={purpose}
          onSaved={saved}
        />
      )}
    </>
  );
}
