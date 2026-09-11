// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: c55e881a5bb7f8b8ca11e8a037ab76be19f338cd54c8929fc09cae9327358560
export type ReportContextType="BATTLE"|"PROFILE"|"HISTORY";
export interface CreateReportRequest{reasonCode:string;contextType:ReportContextType;battleId?:string|null;targetParticipantId:string;note:string;blockAlso:boolean}
export interface CreateReportResponse{reportId:string;status:"SUBMITTED";submittedAt:string;blockId:string|null}
export async function createReport(request:CreateReportRequest,idempotencyKey:string,correlationId?:string):Promise<CreateReportResponse>{const headers:Record<string,string>={"Content-Type":"application/json","Idempotency-Key":idempotencyKey};if(correlationId)headers["X-Correlation-Id"]=correlationId;const response=await fetch("/v1/reports",{method:"POST",credentials:"include",headers,body:JSON.stringify(request)});if(!response.ok)throw new Error(`CreateReport failed with status ${response.status}`);return await response.json() as CreateReportResponse;}
