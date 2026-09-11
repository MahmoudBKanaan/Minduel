// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export interface RequestExportRequest{format:"JSON_ZIP";recentAuthenticationToken:string}
export interface RequestExportResponse{requestId:string;status:"REQUESTED";requestedAt:string}
export async function requestExport(request:RequestExportRequest,idempotencyKey:string,correlationId?:string):Promise<RequestExportResponse>{const headers:Record<string,string>={"Content-Type":"application/json","Idempotency-Key":idempotencyKey};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/privacy/export",{method:"POST",credentials:"include",headers,body:JSON.stringify(request)});if(!response.ok)throw new Error(`RequestExport failed with status ${response.status}`);return await response.json() as RequestExportResponse;}
