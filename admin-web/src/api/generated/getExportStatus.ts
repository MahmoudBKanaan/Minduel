// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export type ExportStatus="REQUESTED"|"PROCESSING"|"READY"|"EXPIRED"|"FAILED";
export interface GetExportStatusResponse{requestId:string;status:ExportStatus;requestedAt:string;expiresAt:string|null;downloadUrl?:string}
export async function getExportStatus(requestId?:string,correlationId?:string):Promise<GetExportStatusResponse>{const query=requestId?`?requestId=${encodeURIComponent(requestId)}`:"";const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch(`/v1/privacy/export${query}`,{method:"GET",credentials:"include",headers});if(!response.ok)throw new Error(`GetExportStatus failed with status ${response.status}`);return await response.json() as GetExportStatusResponse;}
