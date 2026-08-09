// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: e19b1eb4e9295c4a9664857744a4ea54ed58396d80c5182f868bd722eb79d64c
export type ProfileLanguage = "en" | "ar";
export type ProfileContentBoundary =
  | "POLITICS"
  | "RELIGION"
  | "RELATIONSHIPS"
  | "SEXUAL_CONTENT"
  | "SUBSTANCE_USE"
  | "GAMBLING";
export interface ProfileOptionalFields {
  countryBand?: string | null;
  education?: string | null;
  interests?: string[];
  selfDescription?: string | null;
}
export interface ProfileVisibilitySettings {
  countryBand: boolean;
  education: boolean;
  interests: boolean;
  selfDescription: boolean;
}
export interface ProfileMatchingSettings { affinityVector: boolean; interests: boolean; }
export interface GetProfileResponse {
  alias: string;
  avatarId: string;
  optionalFields: ProfileOptionalFields;
  visibilitySettings: ProfileVisibilitySettings;
  matchingSettings: ProfileMatchingSettings;
  language: ProfileLanguage;
  contentBoundaries: ProfileContentBoundary[];
}

export async function getProfile(correlationId?: string): Promise<GetProfileResponse> {
  const headers = correlationId === undefined ? {} : {"X-Correlation-Id": correlationId};
  const response = await fetch("/v1/profile", {credentials: "include", headers});
  if (!response.ok) throw new Error(`GetProfile failed with status ${response.status}`);
  return (await response.json()) as GetProfileResponse;
}
