// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export type DeletionStatus="NONE"|"REQUESTED"|"RESTRICTED"|"PROCESSING"|"COMPLETED"|"RECOVERED";
export interface GetDeletionStatusResponse{requestId?:string;status:DeletionStatus;retainedScopeSummary:string[];completedAt?:string}
export async function getDeletionStatus(correlationId?:string):Promise<GetDeletionStatusResponse>{const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/privacy/deletion",{method:"GET",credentials:"include",headers});if(!response.ok)throw new Error(`GetDeletionStatus failed with status ${response.status}`);return await response.json() as GetDeletionStatusResponse;}
