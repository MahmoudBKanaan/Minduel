import type {PropsWithChildren, ReactNode} from "react";
import {AdminApiError} from "../../api/admin-generated";
import {Banner, Button, Card, EmptyState} from "../../components/Primitives";

export function PageState({
  children,
  loading = false,
  error = null,
  empty = false,
  retry,
  emptyTitle = "No records found",
  emptyDescription = "There is nothing to show for the current authoritative query.",
  emptyAction,
}: PropsWithChildren<{
  readonly loading?: boolean;
  readonly error?: unknown;
  readonly empty?: boolean;
  readonly retry?: () => void;
  readonly emptyTitle?: string;
  readonly emptyDescription?: string;
  readonly emptyAction?: ReactNode;
}>) {
  if (loading) {
    return (
      <div
        aria-busy="true"
        aria-label="Loading authoritative data"
        className="skeleton-page"
        role="status"
      >
        <div className="skeleton skeleton--title" />
        <div className="skeleton-grid">
          <div className="skeleton skeleton--card" />
          <div className="skeleton skeleton--card" />
        </div>
        <div className="skeleton skeleton--table" />
      </div>
    );
  }
  if (error instanceof AdminApiError && error.problem.status === 403) {
    return (
      <Card>
        <EmptyState
          description="The authoritative administrator service denied this operation and recorded the attempt."
          icon="lock"
          title="You do not have access"
        />
        <p className="correlation-row">Correlation ID: {error.problem.correlationId}</p>
      </Card>
    );
  }
  if (error instanceof AdminApiError && [409, 412].includes(error.problem.status)) {
    return (
      <Banner
        action={
          retry === undefined ? undefined : (
            <Button onClick={retry} variant="outlined">
              Refresh current version
            </Button>
          )
        }
        title="A newer version is available"
        tone="warning"
      >
        The server rejected the stale version. Reload before retrying the mutation.
      </Banner>
    );
  }
  if (error !== null) {
    const detail =
      error instanceof AdminApiError
        ? `${error.problem.title} · ${error.problem.code}`
        : "The service could not complete this request.";
    const correlation =
      error instanceof AdminApiError ? error.problem.correlationId : "unavailable";
    return (
      <Card>
        <EmptyState
          action={retry === undefined ? undefined : <Button onClick={retry}>Try again</Button>}
          description={detail}
          icon="warning"
          title={
            error instanceof AdminApiError && [400, 422].includes(error.problem.status)
              ? "Check the entered values"
              : "Service temporarily unavailable"
          }
        />
        <p className="correlation-row">Correlation ID: {correlation}</p>
      </Card>
    );
  }
  if (empty)
    return (
      <Card>
        <EmptyState
          action={emptyAction}
          description={emptyDescription}
          icon="search"
          title={emptyTitle}
        />
      </Card>
    );
  return children;
}
