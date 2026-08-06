// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export interface DeletePushTokenResponse{deleted:boolean}
export async function deletePushToken(tokenId:string,correlationId?:string):Promise<DeletePushTokenResponse>{const headers:Record<string,string>={};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch(`/v1/devices/push-token/${encodeURIComponent(tokenId)}`,{method:"DELETE",credentials:"include",headers});if(!response.ok)throw new Error(`DeletePushToken failed with status ${response.status}`);return await response.json() as DeletePushTokenResponse;}
