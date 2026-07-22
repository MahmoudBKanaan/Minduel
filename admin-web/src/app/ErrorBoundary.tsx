import {Component, type ErrorInfo, type PropsWithChildren, type ReactNode} from "react";

interface State {
  failed: boolean;
}

export class ErrorBoundary extends Component<PropsWithChildren, State> {
  override state: State = {failed: false};
  static getDerivedStateFromError(): State {
    return {failed: true};
  }
  override componentDidCatch(error: Error, info: ErrorInfo): void {
    void error;
    void info;
  }
  override render(): ReactNode {
    return this.state.failed ? (
      <main role="alert">
        <h1>Unable to load administration</h1>
      </main>
    ) : (
      this.props.children
    );
  }
}
