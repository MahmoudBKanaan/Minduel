import {useState} from "react";
import {useQuery} from "@tanstack/react-query";
import {Button, Card, DataTable, Field, Select} from "../../components/Primitives";
import {useAdminRepository} from "./adminRepository";
import {DataValue} from "./ResourceData";
import {humanize, record, recordName, rowsOf, textValue} from "./resourceModel";
import {PageState} from "./PageState";

export function ContentComparison({
  kind,
  id,
}: {
  readonly kind: "QUESTION" | "COMPETITION";
  readonly id: string;
}) {
  const repository = useAdminRepository();
  const [open, setOpen] = useState(false);
  const [fromId, setFromId] = useState("");
  const [submitted, setSubmitted] = useState("");
  const purpose = "Compare content revisions";
  const versions = useQuery({
    queryKey: ["comparison-versions", kind],
    enabled: open,
    queryFn: () =>
      repository.command(kind === "QUESTION" ? "listQuestionVersions" : "listCompetitionVersions", {
        purpose,
        query: {limit: 200},
      }),
  });
  const result = useQuery({
    queryKey: ["content-comparison", kind, submitted, id],
    enabled: Boolean(submitted),
    queryFn: () =>
      repository.command("diffContentVersions", {
        purpose,
        path: {kind},
        query: {fromVersionId: submitted, toVersionId: id},
      }),
  });
  const rows = rowsOf(versions.data);
  const current = rows.find((row) => row.id === id);
  const identity = kind === "QUESTION" ? "questionId" : "competitionId";
  const candidates = rows.filter(
    (row) => row.id !== id && (!current || row[identity] === current[identity]),
  );
  const comparison = record(result.data);
  const changed = Array.isArray(comparison.changedFields)
    ? comparison.changedFields.map(textValue)
    : [];
  return (
    <Card>
      <Button
        variant="outlined"
        onClick={() => {
          setOpen(!open);
        }}
      >
        Compare versions
      </Button>
      {open && (
        <>
          <PageState
            loading={versions.isLoading}
            error={versions.error}
            retry={() => void versions.refetch()}
          >
            {candidates.length ? (
              <form
                onSubmit={(event) => {
                  event.preventDefault();
                  setSubmitted(fromId);
                }}
              >
                <Field label="Earlier version">
                  <Select
                    required
                    value={fromId}
                    onChange={(event) => {
                      setFromId(event.target.value);
                    }}
                  >
                    <option value="">Choose a version…</option>
                    {candidates.map((row) => (
                      <option key={textValue(row.id)} value={textValue(row.id)}>
                        {recordName(row)} · {textValue(row.language)} · Version{" "}
                        {textValue(row.version)}
                      </option>
                    ))}
                  </Select>
                </Field>
                <Button type="submit">Show differences</Button>
              </form>
            ) : (
              <p>No other version of this content is available in the latest 200 records.</p>
            )}
          </PageState>
          {submitted && (
            <PageState
              loading={result.isLoading}
              error={result.error}
              retry={() => void result.refetch()}
            >
              {result.isSuccess &&
                (changed.length ? (
                  <DataTable
                    caption="Version differences"
                    rows={changed}
                    rowKey={(key) => key}
                    columns={[
                      {key: "field", header: "Field", cell: (key) => humanize(key)},
                      {
                        key: "before",
                        header: "Earlier version",
                        cell: (key) => (
                          <DataValue value={record(comparison.from)[key]} name={key} />
                        ),
                      },
                      {
                        key: "after",
                        header: "Current version",
                        cell: (key) => <DataValue value={record(comparison.to)[key]} name={key} />,
                      },
                    ]}
                  />
                ) : (
                  <p>No differences.</p>
                ))}
            </PageState>
          )}
        </>
      )}
    </Card>
  );
}
