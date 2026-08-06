// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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
