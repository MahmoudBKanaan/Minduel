// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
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
