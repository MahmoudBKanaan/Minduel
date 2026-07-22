// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type ReportContextType="BATTLE"|"PROFILE"|"HISTORY";
export interface CreateReportRequest{reasonCode:string;contextType:ReportContextType;battleId?:string|null;targetParticipantId:string;note:string;blockAlso:boolean}
export interface CreateReportResponse{reportId:string;status:"SUBMITTED";submittedAt:string;blockId:string|null}
export async function createReport(request:CreateReportRequest,idempotencyKey:string,correlationId?:string):Promise<CreateReportResponse>{const headers:Record<string,string>={"Content-Type":"application/json","Idempotency-Key":idempotencyKey};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/reports",{method:"POST",credentials:"include",headers,body:JSON.stringify(request)});if(!response.ok)throw new Error(`CreateReport failed with status ${response.status}`);return await response.json() as CreateReportResponse;}
