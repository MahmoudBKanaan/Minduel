// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export interface CreateAppealRequest{moderationActionId:string;statement:string}
export interface CreateAppealResponse{appealId:string;status:"SUBMITTED";submittedAt:string}
export async function createAppeal(request:CreateAppealRequest,idempotencyKey:string,correlationId?:string):Promise<CreateAppealResponse>{const headers:Record<string,string>={"Content-Type":"application/json","Idempotency-Key":idempotencyKey};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/appeals",{method:"POST",credentials:"include",headers,body:JSON.stringify(request)});if(!response.ok)throw new Error(`CreateAppeal failed with status ${response.status}`);return await response.json() as CreateAppealResponse;}
