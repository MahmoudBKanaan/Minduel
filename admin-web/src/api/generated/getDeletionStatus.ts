// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type DeletionStatus="NONE"|"REQUESTED"|"RESTRICTED"|"PROCESSING"|"COMPLETED"|"RECOVERED";
export interface GetDeletionStatusResponse{requestId?:string;status:DeletionStatus;retainedScopeSummary:string[];completedAt?:string}
export async function getDeletionStatus(correlationId?:string):Promise<GetDeletionStatusResponse>{const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/privacy/deletion",{method:"GET",credentials:"include",headers});if(!response.ok)throw new Error(`GetDeletionStatus failed with status ${response.status}`);return await response.json() as GetDeletionStatusResponse;}
