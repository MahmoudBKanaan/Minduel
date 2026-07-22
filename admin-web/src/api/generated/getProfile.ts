// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2a4d5cd1a69058a376baf263790cb5a8c52b7598f79aeb647f93f05266f2fd48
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
