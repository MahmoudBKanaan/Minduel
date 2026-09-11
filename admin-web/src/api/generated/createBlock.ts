// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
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
