// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export interface RegisterPushTokenRequest{deviceId:string;provider:"FCM";token:string;appVersion:string}
export interface RegisterPushTokenResponse{registered:boolean;tokenId:string}
export async function registerPushToken(request:RegisterPushTokenRequest,idempotencyKey:string,correlationId?:string):Promise<RegisterPushTokenResponse>{const headers:Record<string,string>={"Content-Type":"application/json","Idempotency-Key":idempotencyKey};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/devices/push-token",{method:"POST",credentials:"include",headers,body:JSON.stringify(request)});if(!response.ok)throw new Error(`RegisterPushToken failed with status ${response.status}`);return await response.json() as RegisterPushTokenResponse;}
