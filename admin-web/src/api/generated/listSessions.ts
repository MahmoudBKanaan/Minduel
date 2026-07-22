// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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
