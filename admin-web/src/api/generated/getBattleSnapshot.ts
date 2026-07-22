// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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
