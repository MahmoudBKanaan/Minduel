// @generated from contracts/openapi/minduel-v1.yaml. Do not edit manually.
// Contract-SHA256: 2e093a269959e74de90b90645b9c20608abe843d8d3f0dcaafd0e55f69040138
import type {
  ProfileContentBoundary,
  ProfileLanguage,
  ProfileMatchingSettings,
  ProfileOptionalFields,
  ProfileVisibilitySettings,
} from "./getProfile";

export interface ProfileVisibilityPatch {
  countryBand?: boolean;
  educationBand?: boolean;
  interests?: boolean;
  bio?: boolean;
}
export interface ProfileMatchingUsePatch { affinityVector?: boolean; interests?: boolean; }
export interface PatchProfileRequest {
  alias?: string;
  avatarId?: string;
  bio?: string | null;
  countryBand?: string | null;
  educationBand?: string | null;
  interests?: string[];
  visibility?: ProfileVisibilityPatch;
  matchingUse?: ProfileMatchingUsePatch;
  contentBoundaries?: ProfileContentBoundary[];
}
export interface PatchProfileResponse {
  alias: string;
  avatarId: string;
  optionalFields: ProfileOptionalFields;
  visibilitySettings: ProfileVisibilitySettings;
  matchingSettings: ProfileMatchingSettings;
  language: ProfileLanguage;
  contentBoundaries: ProfileContentBoundary[];
  version: number;
}

export async function patchProfile(
  request: PatchProfileRequest,
  idempotencyKey: string,
  correlationId?: string,
): Promise<PatchProfileResponse> {
  const headers: Record<string, string> = {
    "Content-Type": "application/json",
    "Idempotency-Key": idempotencyKey,
  };
  if (correlationId !== undefined) headers["X-Correlation-Id"] = correlationId;
  const response = await fetch("/v1/profile", {
    method: "PATCH",
    credentials: "include",
    headers,
    body: JSON.stringify(request),
  });
  if (!response.ok) throw new Error(`PatchProfile failed with status ${response.status}`);
  return (await response.json()) as PatchProfileResponse;
}
