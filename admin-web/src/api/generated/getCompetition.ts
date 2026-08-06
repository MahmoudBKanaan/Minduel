// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
import type{CatalogueActivityBucket,CompetitionDifficulty}from"./listCompetitions";
export interface GetCompetitionResponse{id:string;conceptualId:string;version:number;title:string;description:string;examples:string[];difficulty:CompetitionDifficulty;duration:number;warnings:string[];activityBucket:CatalogueActivityBucket;joinable:boolean}
export async function getCompetition(id:string,language:"en"|"ar",correlationId?:string):Promise<GetCompetitionResponse>{const headers=correlationId?{"X-Correlation-Id":correlationId}:{};const r=await fetch(`/v1/competitions/${encodeURIComponent(id)}?language=${language}`,{credentials:"include",headers});if(!r.ok)throw new Error(`GetCompetition failed with status ${r.status}`);return await r.json() as GetCompetitionResponse;}
