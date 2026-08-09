// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export type CompetitionDifficulty="BEGINNER"|"INTERMEDIATE"|"ADVANCED"; export type CatalogueActivityBucket="QUIET"|"MODERATE"|"ACTIVE";
export interface CompetitionSummary{competitionId:string;competitionVersionId:string;title:string;summary:string;category:string;difficulty:CompetitionDifficulty;warnings:string[]}
export interface ListCompetitionsResponse{items:CompetitionSummary[];nextCursor:string|null;activityBucket:CatalogueActivityBucket}
export async function listCompetitions(query:Record<string,string>,correlationId?:string):Promise<ListCompetitionsResponse>{const p=new URLSearchParams(query);const headers=correlationId?{"X-Correlation-Id":correlationId}:{};const r=await fetch(`/v1/competitions?${p}`,{credentials:"include",headers});if(!r.ok)throw new Error(`ListCompetitions failed with status ${r.status}`);return await r.json() as ListCompetitionsResponse;}
