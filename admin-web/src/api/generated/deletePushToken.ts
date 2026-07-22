// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export interface DeletePushTokenResponse{deleted:boolean}
export async function deletePushToken(tokenId:string,correlationId?:string):Promise<DeletePushTokenResponse>{const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch(`/v1/devices/push-token/${encodeURIComponent(tokenId)}`,{method:"DELETE",credentials:"include",headers});if(!response.ok)throw new Error(`DeletePushToken failed with status ${response.status}`);return await response.json() as DeletePushTokenResponse;}
