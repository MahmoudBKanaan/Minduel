// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export type ExportStatus="REQUESTED"|"PROCESSING"|"READY"|"EXPIRED"|"FAILED";
export interface GetExportStatusResponse{requestId:string;status:ExportStatus;requestedAt:string;expiresAt:string|null;downloadUrl?:string}
export async function getExportStatus(requestId?:string,correlationId?:string):Promise<GetExportStatusResponse>{const query=requestId?`?requestId=${encodeURIComponent(requestId)}`:"";const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch(`/v1/privacy/export${query}`,{method:"GET",credentials:"include",headers});if(!response.ok)throw new Error(`GetExportStatus failed with status ${response.status}`);return await response.json() as GetExportStatusResponse;}
