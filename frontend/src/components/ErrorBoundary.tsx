import { Component, type ReactNode } from 'react';
import { ErrorState } from './PanelState';

interface ErrorBoundaryProps {
  children: ReactNode;
  /** Replaces the standard message. Calling `reset` shows the children again. */
  fallback?: (error: unknown, reset: () => void) => ReactNode;
}

type ErrorBoundaryState = { failed: false } | { failed: true; error: unknown };

/** Put one around each panel, so that a fault in one never blanks the page. React logs the error. */
export class ErrorBoundary extends Component<ErrorBoundaryProps, ErrorBoundaryState> {
  override state: ErrorBoundaryState = { failed: false };

  static getDerivedStateFromError(error: unknown): ErrorBoundaryState {
    return { failed: true, error };
  }

  private readonly reset = () => this.setState({ failed: false });

  override render() {
    if (!this.state.failed) return this.props.children;
    const { error } = this.state;
    return (
      this.props.fallback?.(error, this.reset) ?? <ErrorState error={error} onRetry={this.reset} />
    );
  }
}
