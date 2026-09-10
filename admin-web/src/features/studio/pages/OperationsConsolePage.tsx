import type {TranslationKey} from "../i18n";
import {useState} from "react";
import {Link} from "react-router";
import {Icon} from "../../../components/Icon";
import {Card, Field, PageHeader, Select} from "../../../components/Primitives";
import {AuthoritativeResourcePage} from "../AuthoritativeResourcePage";
import {useAdminRepository} from "../adminRepository";
import {navigation} from "../navigation";
import {useStudio} from "../StudioContext";

export function OperationsConsolePage() {
  const repository = useAdminRepository();
  const {permissions, t} = useStudio();
  const [view, setView] = useState("directory");
  return (
    <div className="operations-console-page">
      <PageHeader
        title="Operations console"
        description="Open a management workspace, review administrator sessions, or record access reviews."
      />
      <Card className="workspace-selector-card">
        <Field label="Workspace">
          <Select
            value={view}
            onChange={(event) => {
              setView(event.target.value);
            }}
          >
            <option value="directory">Management workspaces</option>
            <option value="sessions">Administrator sessions</option>
            {permissions.includes("AUDIT_READ") && <option value="reviews">Access reviews</option>}
          </Select>
        </Field>
      </Card>
      {view === "directory" && (
        <div className="workspace-grid">
          {navigation.map((group) => {
            const items = group.items.filter(
              (item) =>
                item.path !== "/operations/console" &&
                item.permissions.some((permission) => permissions.includes(permission)),
            );
            return items.length ? (
              <Card key={group.labelKey}>
                <h2>{t(group.labelKey as TranslationKey)}</h2>
                <ul className="resource-list">
                  {items.map((item) => (
                    <li key={item.path}>
                      <Link className="workspace-link" to={item.path}>
                        <span>{t(item.labelKey as TranslationKey)}</span>
                        <Icon name="chevron" />
                      </Link>
                    </li>
                  ))}
                </ul>
              </Card>
            ) : null;
          })}
        </div>
      )}
      {view === "sessions" && (
        <AuthoritativeResourcePage
          title="Administrator sessions"
          description="Review your active administrator sessions and revoke individual sessions."
          purpose="Administrator session review"
          query={(purpose) => repository.command("listAdministratorSessions", {purpose})}
          queryKey={["admin-sessions"]}
          mutations={[
            {
              operation: "revokeAdministratorSession",
              label: "Revoke selected session",
              selection: true,
              path: (row) => ({sessionId: String(row.id)}),
              initialBody: {},
            },
          ]}
        />
      )}
      {view === "reviews" && (
        <AuthoritativeResourcePage
          title="Access reviews"
          description="Review historical access decisions and record a new review."
          purpose="Administrator access review"
          query={(purpose) => repository.command("listAccessReviews", {purpose})}
          queryKey={["access-reviews"]}
          mutations={[
            {
              operation: "recordAccessReviewDecision",
              label: "Record access review",
              prefill: false,
              initialBody: {administratorId: "", decision: "RETAIN", summary: "", changeReason: ""},
            },
          ]}
        />
      )}
    </div>
  );
}
