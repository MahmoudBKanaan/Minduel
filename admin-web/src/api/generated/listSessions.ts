// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export type SessionRiskState = "NORMAL" | "ELEVATED" | "HIGH";
export interface SessionSummary {
  sessionId: string;
  deviceName: string;
  createdAt: string;
  lastSeenAt: string;
  current: boolean;
  riskState: SessionRiskState;
}
export interface ListSessionsResponse { sessions: SessionSummary[]; }

export async function listSessions(correlationId?: string): Promise<ListSessionsResponse> {
  const response = await fetch("/v1/sessions", {
    credentials: "include",
    headers: correlationId === undefined ? {} : {"X-Correlation-Id": correlationId},
  });
  if (!response.ok) throw new Error(`ListSessions failed with status ${response.status}`);
  return (await response.json()) as ListSessionsResponse;
}
