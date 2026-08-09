import {useQuery} from "@tanstack/react-query";
import {useState} from "react";
import {useParams} from "react-router";
import {Button, Card, Field, PageHeader, TextInput} from "../../../components/Primitives";
import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {PageState} from "../PageState";
import {useAdminRepository} from "../adminRepository";

export function SupportAccountLookupPage() {
  const repository = useAdminRepository();
  const [accountId, setAccountId] = useState("");
  const [requestedId, setRequestedId] = useState<string | null>(null);
  const result = useQuery({
    queryKey: ["support", "account", requestedId],
    queryFn: () => repository.supportAccount("Participant account support", requestedId ?? ""),
    enabled: requestedId !== null,
  });
  return (
    <>
      <PageHeader
        description="Resolve a participant UUID through the minimised support-safe projection."
        title="Support account lookup"
      />
      <Card>
        <Field label="Participant account UUID">
          <TextInput
            onChange={(event) => {
              setAccountId(event.target.value);
            }}
            value={accountId}
          />
        </Field>
        <Button
          disabled={!/^[0-9a-f-]{36}$/i.test(accountId)}
          onClick={() => {
            setRequestedId(accountId);
          }}
        >
          Query authoritative account
        </Button>
      </Card>
      {requestedId === null ? null : (
        <PageState
          empty={result.isSuccess && result.data === undefined}
          error={result.error}
          loading={result.isLoading}
          retry={() => void result.refetch()}
        >
          <Card>
            <pre>{JSON.stringify(result.data, null, 2)}</pre>
          </Card>
        </PageState>
      )}
    </>
  );
}
export function SessionSupportPage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      description="Minimised server-side participant sessions; tokens and private identity data are excluded."
      mutation={{
        operation: "revokeParticipantSessions",
        label: "Revoke participant sessions",
        path: {resourceId: id},
        initialBody: {changeReason: ""},
      }}
      purpose="Participant session support"
      query={(purpose) => repository.supportSessions(purpose, id)}
      queryKey={["support", "sessions", id]}
      title="Participant sessions"
    />
  );
}
export function TechnicalStatePage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      description="Support-safe account, queue, battle and technical projection without affinity vectors or moderation narratives."
      purpose="Participant technical support"
      query={(purpose) => repository.supportTechnical(purpose, id)}
      queryKey={["support", "technical", id]}
      title="Technical state"
    />
  );
}
export function FeatureFlagsPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Typed LOCAL feature flags with optimistic version enforcement and immutable configuration audit."
      mutation={{
        operation: "putFeatureFlag",
        label: "Update feature flag",
        path: {configKey: "replace-with-flag-key"},
        initialBody: {
          environment: "LOCAL",
          expectedVersion: 0,
          enabled: false,
          value: {},
          changeReason: "",
        },
      }}
      purpose="Local feature flag administration"
      query={(purpose) => repository.featureFlags(purpose)}
      queryKey={["configuration", "feature-flags"]}
      title="Feature flags"
    />
  );
}
export function KillSwitchesPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Safety and operational kill switches read and mutated through the authoritative backend."
      mutation={{
        operation: "putKillSwitch",
        label: "Update kill switch",
        path: {configKey: "replace-with-switch-name"},
        initialBody: {environment: "LOCAL", expectedVersion: 0, active: true, changeReason: ""},
      }}
      purpose="Local kill-switch administration"
      query={(purpose) => repository.killSwitches(purpose)}
      queryKey={["configuration", "kill-switches"]}
      title="Kill switches"
    />
  );
}
export function RuntimeConfigurationPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      description="Versioned typed LOCAL runtime configuration; stale updates are rejected by the server."
      mutation={{
        operation: "putRuntimeConfiguration",
        label: "Update runtime configuration",
        path: {configKey: "replace-with-config-key"},
        initialBody: {
          environment: "LOCAL",
          expectedVersion: 0,
          schemaVersion: 1,
          value: {},
          changeReason: "",
        },
      }}
      purpose="Local runtime configuration administration"
      query={(purpose) => repository.runtimeConfiguration(purpose)}
      queryKey={["configuration", "runtime"]}
      title="Runtime configuration"
    />
  );
}
