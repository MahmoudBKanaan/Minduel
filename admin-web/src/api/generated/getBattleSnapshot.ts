// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export type BattleSnapshotState = "LOBBY" | "ACTIVE" | "SCORING" | "COMPLETED" | "CANCELLED";
export interface BattleParticipantState {
  participantId: string; ready: boolean; connected: boolean; submittedCurrentAction: boolean;
}
export interface SafeBattleOpponent {
  participantId: string; alias: string; avatarId: string; ready: boolean; connected: boolean;
}
export interface GetBattleSnapshotResponse {
  battleId: string; state: BattleSnapshotState; sequence: number; deadline: string | null;
  participant: BattleParticipantState; opponent: SafeBattleOpponent;
}
export async function getBattleSnapshot(
  battleId: string, afterSequence?: number, correlationId?: string,
): Promise<GetBattleSnapshotResponse> {
  const query = afterSequence === undefined ? "" : `?afterSequence=${encodeURIComponent(afterSequence)}`;
  const headers: Record<string, string> = {};
  if (correlationId) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch(`/v1/battles/${encodeURIComponent(battleId)}/snapshot${query}`, {
    method: "GET", credentials: "include", headers,
  });
  if (!response.ok) throw new Error(`GetBattleSnapshot failed with status ${response.status}`);
  return await response.json() as GetBattleSnapshotResponse;
}
