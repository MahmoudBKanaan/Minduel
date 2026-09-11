// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export interface DeletePushTokenResponse{deleted:boolean}
export async function deletePushToken(tokenId:string,correlationId?:string):Promise<DeletePushTokenResponse>{const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch(`/v1/devices/push-token/${encodeURIComponent(tokenId)}`,{method:"DELETE",credentials:"include",headers});if(!response.ok)throw new Error(`DeletePushToken failed with status ${response.status}`);return await response.json() as DeletePushTokenResponse;}
