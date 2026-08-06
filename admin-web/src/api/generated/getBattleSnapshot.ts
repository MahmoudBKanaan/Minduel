// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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
