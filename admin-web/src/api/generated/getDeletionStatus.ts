// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export type DeletionStatus="NONE"|"REQUESTED"|"RESTRICTED"|"PROCESSING"|"COMPLETED"|"RECOVERED";
export interface GetDeletionStatusResponse{requestId?:string;status:DeletionStatus;retainedScopeSummary:string[];completedAt?:string}
export async function getDeletionStatus(correlationId?:string):Promise<GetDeletionStatusResponse>{const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/privacy/deletion",{method:"GET",credentials:"include",headers});if(!response.ok)throw new Error(`GetDeletionStatus failed with status ${response.status}`);return await response.json() as GetDeletionStatusResponse;}
