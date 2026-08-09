// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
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
