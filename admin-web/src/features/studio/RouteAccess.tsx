import type {PropsWithChildren} from "react";
import type {AdminPermission} from "../../api/admin-generated";
import {Card, EmptyState} from "../../components/Primitives";
import {useStudio} from "./StudioContext";
import type {Role} from "./types";

export function RequireRole({
  roles,
  children,
}: PropsWithChildren<{readonly roles: readonly Role[]}>) {
  const {roles: sessionRoles} = useStudio();

  if (!roles.some((role) => sessionRoles.includes(role))) {
    return (
      <Card>
        <EmptyState
          description="Your current role does not permit this operation. This access attempt must be recorded by the authoritative administrator service."
          icon="lock"
          title="You do not have access"
        />
      </Card>
    );
  }

  return children;
}

export function RequirePermission({
  permissions,
  children,
}: PropsWithChildren<{readonly permissions: readonly AdminPermission[]}>) {
  const {permissions: granted} = useStudio();
  if (!permissions.some((permission) => granted.includes(permission))) {
    return (
      <Card>
        <EmptyState
          description="The server-provided administrator permissions do not permit this operation."
          icon="lock"
          title="You do not have access"
        />
      </Card>
    );
  }
  return children;
}
