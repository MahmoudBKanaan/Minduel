// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export interface RequestExportRequest{format:"JSON_ZIP";recentAuthenticationToken:string}
export interface RequestExportResponse{requestId:string;status:"REQUESTED";requestedAt:string}
export async function requestExport(request:RequestExportRequest,idempotencyKey:string,correlationId?:string):Promise<RequestExportResponse>{const headers:Record<string,string>={"Content-Type":"application/json","Idempotency-Key":idempotencyKey};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/privacy/export",{method:"POST",credentials:"include",headers,body:JSON.stringify(request)});if(!response.ok)throw new Error(`RequestExport failed with status ${response.status}`);return await response.json() as RequestExportResponse;}
