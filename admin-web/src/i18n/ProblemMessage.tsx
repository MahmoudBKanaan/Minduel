export interface SafeProblem {
  readonly code: string;
  readonly correlationId: string;
}

export interface ProblemMessageProps {
  readonly problem: SafeProblem;
  readonly translate: (key: string) => string;
}

export function ProblemMessage({problem, translate}: ProblemMessageProps) {
  const messageKey = `error.${problem.code.toLowerCase()}`;
  return (
    <section role="alert">
      <p>{translate(messageKey)}</p>
      <p data-testid="problem-correlation-id">
        {translate("error.correlation_id_label")}: <bdi>{problem.correlationId}</bdi>
      </p>
    </section>
  );
}
