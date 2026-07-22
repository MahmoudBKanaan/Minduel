// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
import type{CatalogueActivityBucket,CompetitionDifficulty}from"./listCompetitions";
export interface GetCompetitionResponse{id:string;conceptualId:string;version:number;title:string;description:string;examples:string[];difficulty:CompetitionDifficulty;duration:number;warnings:string[];activityBucket:CatalogueActivityBucket;joinable:boolean}
export async function getCompetition(id:string,language:"en"|"ar",correlationId?:string):Promise<GetCompetitionResponse>{const headers=correlationId?{"X-Correlation-Id":correlationId}:{};const r=await fetch(`/v1/competitions/${encodeURIComponent(id)}?language=${language}`,{credentials:"include",headers});if(!r.ok)throw new Error(`GetCompetition failed with status ${r.status}`);return await r.json() as GetCompetitionResponse;}
