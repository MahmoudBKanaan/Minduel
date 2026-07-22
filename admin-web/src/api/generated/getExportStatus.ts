// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type ExportStatus="REQUESTED"|"PROCESSING"|"READY"|"EXPIRED"|"FAILED";
export interface GetExportStatusResponse{requestId:string;status:ExportStatus;requestedAt:string;expiresAt:string|null;downloadUrl?:string}
export async function getExportStatus(requestId?:string,correlationId?:string):Promise<GetExportStatusResponse>{const query=requestId?`?requestId=${encodeURIComponent(requestId)}`:"";const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch(`/v1/privacy/export${query}`,{method:"GET",credentials:"include",headers});if(!response.ok)throw new Error(`GetExportStatus failed with status ${response.status}`);return await response.json() as GetExportStatusResponse;}
