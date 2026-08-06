// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export type DeletionStatus="NONE"|"REQUESTED"|"RESTRICTED"|"PROCESSING"|"COMPLETED"|"RECOVERED";
export interface GetDeletionStatusResponse{requestId?:string;status:DeletionStatus;retainedScopeSummary:string[];completedAt?:string}
export async function getDeletionStatus(correlationId?:string):Promise<GetDeletionStatusResponse>{const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/privacy/deletion",{method:"GET",credentials:"include",headers});if(!response.ok)throw new Error(`GetDeletionStatus failed with status ${response.status}`);return await response.json() as GetDeletionStatusResponse;}
