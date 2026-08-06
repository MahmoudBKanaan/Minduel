// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
export type CompetitionDifficulty="BEGINNER"|"INTERMEDIATE"|"ADVANCED"; export type CatalogueActivityBucket="QUIET"|"MODERATE"|"ACTIVE";
export interface CompetitionSummary{competitionId:string;competitionVersionId:string;title:string;summary:string;category:string;difficulty:CompetitionDifficulty;warnings:string[]}
export interface ListCompetitionsResponse{items:CompetitionSummary[];nextCursor:string|null;activityBucket:CatalogueActivityBucket}
export async function listCompetitions(query:Record<string,string>,correlationId?:string):Promise<ListCompetitionsResponse>{const p=new URLSearchParams(query);const headers=correlationId?{"X-Correlation-Id":correlationId}:{};const r=await fetch(`/v1/competitions?${p}`,{credentials:"include",headers});if(!r.ok)throw new Error(`ListCompetitions failed with status ${r.status}`);return await r.json() as ListCompetitionsResponse;}
