// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type HistoryOutcome = "WIN" | "LOSS" | "DRAW" | "CANCELLED";
export interface HistoryBattle {
  battleId: string; competition: {competitionVersionId: string; title: string}; date: string;
  outcome: HistoryOutcome; rawOwnScore: number; adjustedOwnScore: number; opponentAlias: string | null;
}
export interface GetHistoryResponse { items: HistoryBattle[]; nextCursor: string | null }
export async function getHistory(
  language: "en" | "ar", cursor?: string, limit = 20, correlationId?: string,
): Promise<GetHistoryResponse> {
  const query = new URLSearchParams({language, limit: String(limit)});
  if (cursor) query.set("cursor", cursor);
  const headers: Record<string, string> = {};
  if (correlationId) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch(`/v1/history?${query}`, {method: "GET", credentials: "include", headers});
  if (!response.ok) throw new Error(`GetHistory failed with status ${response.status}`);
  return await response.json() as GetHistoryResponse;
}
