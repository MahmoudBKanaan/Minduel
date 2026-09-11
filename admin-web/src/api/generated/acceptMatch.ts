// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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
