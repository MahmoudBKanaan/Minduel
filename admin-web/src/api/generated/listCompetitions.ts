// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
export type CompetitionDifficulty="BEGINNER"|"INTERMEDIATE"|"ADVANCED"; export type CatalogueActivityBucket="QUIET"|"MODERATE"|"ACTIVE";
export interface CompetitionSummary{competitionId:string;competitionVersionId:string;title:string;summary:string;category:string;difficulty:CompetitionDifficulty;warnings:string[]}
export interface ListCompetitionsResponse{items:CompetitionSummary[];nextCursor:string|null;activityBucket:CatalogueActivityBucket}
export async function listCompetitions(query:Record<string,string>,correlationId?:string):Promise<ListCompetitionsResponse>{const p=new URLSearchParams(query);const headers=correlationId?{"X-Correlation-Id":correlationId}:{};const r=await fetch(`/v1/competitions?${p}`,{credentials:"include",headers});if(!r.ok)throw new Error(`ListCompetitions failed with status ${r.status}`);return await r.json() as ListCompetitionsResponse;}
