import type {PropsWithChildren} from "react";
import {ErrorBoundary} from "./ErrorBoundary";
import {MinduelQueryClientProvider} from "./QueryClientProvider";

export function Providers({children}: PropsWithChildren) {
  return (
    <ErrorBoundary>
      <MinduelQueryClientProvider>{children}</MinduelQueryClientProvider>
    </ErrorBoundary>
  );
}
