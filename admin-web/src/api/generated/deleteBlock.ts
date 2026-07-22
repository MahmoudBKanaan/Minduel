// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export interface DeleteBlockRequest { blockId: string; }
export interface DeleteBlockResponse { removed: boolean; }

export async function deleteBlock(
  request: DeleteBlockRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<DeleteBlockResponse> {
  const headers: Record<string, string> = {"Idempotency-Key": idempotencyKey};
  if (correlationId !== undefined) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch(`/v1/blocks/${encodeURIComponent(request.blockId)}`, {
    method: "DELETE",
    credentials: "include",
    headers,
  });
  if (!response.ok) throw new Error(`DeleteBlock failed with status ${response.status}`);
  return (await response.json()) as DeleteBlockResponse;
}
