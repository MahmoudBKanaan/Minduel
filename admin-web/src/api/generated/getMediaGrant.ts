// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export interface GetMediaGrantRequest {
  participantSessionId: string;
  clientProtocolVersion: string;
  e2eePublicKey: string;
}
export interface MediaIceServer { urls: string[]; username: string | null; credential: string | null }
export interface GetMediaGrantResponse {
  serverUrl: string;
  roomName: string;
  participantToken: string;
  expiresAt: string;
  e2eeEnvelope: string;
  iceServers: MediaIceServer[];
}
export async function getMediaGrant(
  battleId: string,
  request: GetMediaGrantRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<GetMediaGrantResponse> {
  const headers: Record<string, string> = {"Content-Type": "application/json", "Idempotency-Key": idempotencyKey};
  if (correlationId) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch(`/v1/battles/${encodeURIComponent(battleId)}/media-grant`, {
    method: "POST", credentials: "include", headers, body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`GetMediaGrant failed with status ${response.status}`);
  return await response.json() as GetMediaGrantResponse;
}
