// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
import type{CatalogueActivityBucket,CompetitionDifficulty}from"./listCompetitions";
export interface GetCompetitionResponse{id:string;conceptualId:string;version:number;title:string;description:string;examples:string[];difficulty:CompetitionDifficulty;duration:number;warnings:string[];activityBucket:CatalogueActivityBucket;joinable:boolean}
export async function getCompetition(id:string,language:"en"|"ar",correlationId?:string):Promise<GetCompetitionResponse>{const headers=correlationId?{"X-Correlation-Id":correlationId}:{};const r=await fetch(`/v1/competitions/${encodeURIComponent(id)}?language=${language}`,{credentials:"include",headers});if(!r.ok)throw new Error(`GetCompetition failed with status ${r.status}`);return await r.json() as GetCompetitionResponse;}
