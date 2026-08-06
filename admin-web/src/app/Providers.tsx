import type {PropsWithChildren} from "react";
import {StudioProvider} from "../features/studio/StudioContext";
import {ErrorBoundary} from "./ErrorBoundary";
import {MinduelQueryClientProvider} from "./QueryClientProvider";

export function Providers({children}: PropsWithChildren) {
  return (
    <ErrorBoundary>
      <MinduelQueryClientProvider>
        <StudioProvider>{children}</StudioProvider>
      </MinduelQueryClientProvider>
    </ErrorBoundary>
  );
}
