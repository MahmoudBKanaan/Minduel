// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export interface RequestExportRequest{format:"JSON_ZIP";recentAuthenticationToken:string}
export interface RequestExportResponse{requestId:string;status:"REQUESTED";requestedAt:string}
export async function requestExport(request:RequestExportRequest,idempotencyKey:string,correlationId?:string):Promise<RequestExportResponse>{const headers:Record<string,string>={"Content-Type":"application/json","Idempotency-Key":idempotencyKey};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/privacy/export",{method:"POST",credentials:"include",headers,body:JSON.stringify(request)});if(!response.ok)throw new Error(`RequestExport failed with status ${response.status}`);return await response.json() as RequestExportResponse;}
