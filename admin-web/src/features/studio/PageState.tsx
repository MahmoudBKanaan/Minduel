import type {PropsWithChildren, ReactNode} from "react";
import {Banner, Button, Card, EmptyState} from "../../components/Primitives";
import {useStudio} from "./StudioContext";

export function PageState({
  children,
  emptyTitle = "No records found",
  emptyDescription = "There is nothing to show for the current filters.",
  emptyAction,
}: PropsWithChildren<{
  readonly emptyTitle?: string;
  readonly emptyDescription?: string;
  readonly emptyAction?: ReactNode;
}>) {
  const {previewState, setPreviewState} = useStudio();

  if (previewState === "loading") {
    return (
      <div aria-busy="true" aria-label="Loading page" className="skeleton-page">
        <div className="skeleton skeleton--title" />
        <div className="skeleton-grid">
          <div className="skeleton skeleton--card" />
          <div className="skeleton skeleton--card" />
          <div className="skeleton skeleton--card" />
          <div className="skeleton skeleton--card" />
        </div>
        <div className="skeleton skeleton--table" />
      </div>
    );
  }

  if (previewState === "empty") {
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
  }

  if (previewState === "error") {
    return (
      <Card>
        <EmptyState
          action={
            <Button
              onClick={() => {
                setPreviewState("normal");
              }}
            >
              Try again
            </Button>
          }
          description="The service could not complete this request. No sensitive technical details were exposed."
          icon="warning"
          title="Service temporarily unavailable"
        />
        <p className="correlation-row">Correlation ID: ADM-9F28-7A11</p>
      </Card>
    );
  }

  if (previewState === "forbidden") {
    return (
      <Card>
        <EmptyState
          description="Your current role does not permit this operation. This access attempt is recorded."
          icon="lock"
          title="You do not have access"
        />
      </Card>
    );
  }

  return (
    <>
      {previewState === "stale" ? (
        <Banner
          action={
            <Button
              onClick={() => {
                setPreviewState("normal");
              }}
              variant="outlined"
            >
              Refresh now
            </Button>
          }
          title="A newer version is available"
          tone="warning"
        >
          Another authorised editor changed this record. Refresh before making a decision.
        </Banner>
      ) : null}
      {children}
    </>
  );
}
