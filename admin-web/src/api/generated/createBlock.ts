// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type BlockContextType = "BATTLE" | "REPORT" | "HISTORY";
export interface CreateBlockRequest {
  targetParticipantId: string;
  contextType: BlockContextType;
  contextId: string;
}
export interface CreateBlockResponse { blockId: string; createdAt: string; active: true; }

export async function createBlock(
  request: CreateBlockRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<CreateBlockResponse> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    "Idempotency-Key": idempotencyKey,
  };
  if (correlationId !== undefined) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch("/v1/blocks", {
    method: "POST",
    credentials: "include",
    headers,
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`CreateBlock failed with status ${response.status}`);
  return (await response.json()) as CreateBlockResponse;
}
