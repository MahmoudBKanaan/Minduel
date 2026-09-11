import {textValue} from "../resourceModel";
import {useQuery, useQueryClient} from "@tanstack/react-query";
import {useState} from "react";
import {Link, useParams} from "react-router";
import {Button, Card, Field, PageHeader, TextInput} from "../../../components/Primitives";
import {AuthoritativeResourcePage, type MutationDefinition} from "../AuthoritativeResourcePage";
import {PageState} from "../PageState";
import {RecordDetails} from "../ResourceData";
import {RecordActions} from "../RecordForm";
import {record} from "../resourceModel";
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
        title="Support account lookup"
        description="Find an account to review its status, devices and active sessions."
      />
      <Card>
        <form
          onSubmit={(event) => {
            event.preventDefault();
            setRequestedId(accountId.trim());
          }}
        >
          <Field label="Participant account ID">
            <TextInput
              required
              pattern="[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
              value={accountId}
              onChange={(event) => {
                setAccountId(event.target.value);
              }}
            />
          </Field>
          <Button type="submit" disabled={result.isFetching}>
            Find account
          </Button>
        </form>
      </Card>
      {requestedId && (
        <PageState
          loading={result.isLoading}
          error={result.error}
          retry={() => void result.refetch()}
        >
          <Card>
            <RecordDetails data={record(result.data)} />
            {result.isSuccess && (
              <div className="resource-actions">
                <Link to={`/support/sessions/${requestedId}`}>View sessions</Link>
                <Link to={`/support/technical/${requestedId}`}>View technical state</Link>
              </div>
            )}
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
      area="sessions"
      title="Participant sessions"
      description="Review device sessions and revoke access when needed."
      purpose="Participant session support"
      query={(purpose) => repository.supportSessions(purpose, id)}
      queryKey={["support", "sessions", id]}
      mutations={[
        {
          operation: "revokeParticipantSessions",
          label: "Revoke all participant sessions",
          path: {resourceId: id},
          prefill: false,
          initialBody: {changeReason: ""},
        },
      ]}
    >
      <Link to="/support/accounts">Back to account lookup</Link>
    </AuthoritativeResourcePage>
  );
}
export function TechnicalStatePage() {
  const repository = useAdminRepository();
  const {id = ""} = useParams();
  return (
    <AuthoritativeResourcePage
      title="Technical state"
      description="Review device, authentication and privacy-request health without private assessment or moderation data."
      purpose="Participant technical support"
      query={(purpose) => repository.supportTechnical(purpose, id)}
      queryKey={["support", "technical", id]}
    >
      <Link to={`/support/sessions/${id}`}>View participant sessions</Link>
    </AuthoritativeResourcePage>
  );
}
function configurationActions(runtime: boolean): MutationDefinition[] {
  const operation = runtime ? "putRuntimeConfiguration" : "putFeatureFlag";
  const initialBody = {
    environment: "LOCAL",
    expectedVersion: null,
    ...(runtime ? {schemaVersion: 1} : {enabled: false}),
    value: {type: "BOOLEAN", value: false},
    changeReason: "",
  };
  return [
    {
      operation,
      label: runtime ? "Update runtime configuration" : "Update feature flag",
      selection: true,
      path: (row) => ({configKey: textValue(row.key)}),
      initialBody,
    },
  ];
}
function CreateConfiguration({runtime = false}: {readonly runtime?: boolean}) {
  const client = useQueryClient();
  return (
    <RecordActions
      definitions={[
        {
          operation: runtime ? "putRuntimeConfiguration" : "putFeatureFlag",
          label: runtime ? "Create runtime configuration" : "Create feature flag",
          pathFields: ["configKey"],
          prefill: false,
          initialBody: {
            configKey: "",
            environment: "LOCAL",
            expectedVersion: null,
            ...(runtime ? {schemaVersion: 1} : {enabled: false}),
            value: {type: "BOOLEAN", value: false},
            changeReason: "",
          },
        },
      ]}
      purpose="Local configuration creation"
      onSaved={async () => {
        await client.invalidateQueries();
      }}
    />
  );
}
export function FeatureFlagsPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="configuration"
      title="Feature flags"
      description="Select a feature to change its availability and settings in the local environment."
      purpose="Local feature flag administration"
      query={(purpose) => repository.featureFlags(purpose)}
      queryKey={["configuration", "feature-flags"]}
      mutations={configurationActions(false)}
    >
      <CreateConfiguration />
    </AuthoritativeResourcePage>
  );
}
export function KillSwitchesPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="configuration"
      title="Kill switches"
      description="Activate a switch to restrict its feature. Inactive switches allow normal feature policy to apply."
      purpose="Local kill-switch administration"
      query={(purpose) => repository.killSwitches(purpose)}
      queryKey={["configuration", "kill-switches"]}
      mutations={[
        {
          operation: "putKillSwitch",
          label: "Update kill switch",
          selection: true,
          path: (row) => ({configKey: textValue(row.key)}),
          initialBody: {
            environment: "LOCAL",
            expectedVersion: null,
            active: false,
            changeReason: "",
          },
        },
      ]}
    />
  );
}
export function RuntimeConfigurationPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="configuration"
      title="Runtime configuration"
      description="Review and update versioned local settings using their declared value types."
      purpose="Local runtime configuration administration"
      query={(purpose) => repository.runtimeConfiguration(purpose)}
      queryKey={["configuration", "runtime"]}
      mutations={configurationActions(true)}
    >
      <CreateConfiguration runtime />
    </AuthoritativeResourcePage>
  );
}

export function ConsentPoliciesPage() {
  const repository = useAdminRepository();
  return (
    <AuthoritativeResourcePage
      area="configuration"
      title="Consent policies"
      description="Review the complete English and Arabic text shown in the app. Saving publishes a new immutable policy version and preserves prior acceptance evidence."
      purpose="Consent policy administration"
      query={(purpose) => repository.consentPolicies(purpose)}
      queryKey={["configuration", "consent-policies"]}
      mutations={[
        {
          operation: "publishConsentPolicy",
          label: "Publish updated policy",
          selection: true,
          path: (row) => ({policyType: textValue(row.policyType)}),
          initialBody: {
            expectedPolicyVersion: "",
            version: "",
            englishTitle: "",
            englishBody: "",
            arabicTitle: "",
            arabicBody: "",
            changeReason: "",
          },
        },
      ]}
    />
  );
}
