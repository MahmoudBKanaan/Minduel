// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export type AcceptMatchDecision = "ACCEPT" | "DECLINE";
export type AcceptMatchState = "PENDING" | "ACCEPTED" | "DECLINED" | "EXPIRED";
export interface AcceptMatchRequest { decision: AcceptMatchDecision; expectedLeaseVersion: number }
export interface AcceptMatchResponse {
  matchId: string;
  state: AcceptMatchState;
  leaseExpiresAt: string;
  battleId: string | null;
}
export async function acceptMatch(
  matchId: string,
  request: AcceptMatchRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<AcceptMatchResponse> {
  const headers: Record<string, string> = {"Content-Type": "application/json", "Idempotency-Key": idempotencyKey};
  if (correlationId) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch(`/v1/matches/${encodeURIComponent(matchId)}/accept`, {
    method: "POST", credentials: "include", headers, body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`AcceptMatch failed with status ${response.status}`);
  return await response.json() as AcceptMatchResponse;
}
