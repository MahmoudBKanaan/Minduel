// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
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
