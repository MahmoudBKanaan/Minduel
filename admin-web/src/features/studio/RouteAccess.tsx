import type {PropsWithChildren} from "react";
import {Card, EmptyState} from "../../components/Primitives";
import {useStudio} from "./StudioContext";
import type {Role} from "./types";

export function RequireRole({
  roles,
  children,
}: PropsWithChildren<{readonly roles: readonly Role[]}>) {
  const {previewRole} = useStudio();

  if (!roles.includes(previewRole)) {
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
