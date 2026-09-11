import type {AdminResource} from "../../api/admin-generated";

export type RecordData = Record<string, unknown>;
export function textValue(value: unknown): string {
  return typeof value === "string"
    ? value
    : typeof value === "number" || typeof value === "boolean"
      ? String(value)
      : "";
}
export function localDateTime(value: string): string {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "";
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
}
export function record(value: unknown): RecordData {
  return typeof value === "object" && value !== null && !Array.isArray(value)
    ? (value as RecordData)
    : {};
}
export function decoded(value: unknown): unknown {
  if (typeof value !== "string" || !/^[[{]/.test(value.trim())) return value;
  try {
    return JSON.parse(value) as unknown;
  } catch {
    return value;
  }
}
export function rowsOf(value: unknown): AdminResource[] {
  return (Array.isArray(value) ? value : value == null ? [] : [value]).map((item) => record(item));
}
const fieldLabels: Record<string, string> = {
  id: "Record ID",
  accountId: "Participant ID",
  valueJson: "Setting",
  lockVersion: "Revision",
  ephemeral: "Waiting participants",
  stableKey: "Content key",
  vector: "Affinity preferences",
  affinityTarget: "Affinity preferences",
  expectedItems: "Assessment items",
  sourceRef: "Source reference",
  licenceRef: "Licence reference",
  semanticVersion: "Pack version",
  exportObjectKey: "Export file reference",
  retainedScope: "Retained data scope",
};
export function humanize(key: string): string {
  if (fieldLabels[key]) return fieldLabels[key];
  return key
    .replace(/([a-z0-9])([A-Z])/g, "$1 $2")
    .replace(/[_-]/g, " ")
    .replace(/\bUUID\b/g, "ID")
    .toLowerCase()
    .replace(/^./, (c) => c.toUpperCase());
}
export function recordName(row: RecordData): string {
  const name =
    row.title ??
    row.englishTitle ??
    row.policyType ??
    row.wording ??
    row.displayName ??
    row.deviceDisplayName ??
    row.stableKey ??
    row.key ??
    row.switchName ??
    row.processorKey ??
    row.action ??
    row.semanticVersion ??
    row.reasonCode ??
    row.id;
  return typeof name === "string" ? name : "Record";
}
export function versionOf(row: RecordData): number | null {
  const version = row.lockVersion ?? row.version;
  return typeof version === "number" ? version : null;
}
export function contentKind(row: RecordData): string {
  return textValue(
    row.kind ??
      (row.questionId !== undefined || row.wording !== undefined ? "QUESTION" : "COMPETITION"),
  ).toUpperCase();
}
export function resourceLink(row: RecordData, area: string): string | undefined {
  const id = textValue(row.id ?? "");
  if (!id) return undefined;
  const escaped = encodeURIComponent(id);
  if (area === "content")
    return `/content/${contentKind(row) === "QUESTION" ? "questions" : "competitions"}/${escaped}`;
  if (area === "reports" && row.caseId)
    return `/moderation/reports/${encodeURIComponent(textValue(row.caseId))}`;
  if (area === "privacy")
    return `/privacy/${row.type === "DELETION" ? "deletions" : "exports"}/${escaped}`;
  if (area === "audit") return `/audit/${escaped}`;
  if (area === "release") return `/release/evidence/${escaped}`;
  return undefined;
}

export const affinityDimensions = [
  "Openness / intellect",
  "Conscientiousness",
  "Extraversion",
  "Agreeableness",
  "Emotional stability",
  "Turn-taking preference",
  "Directness",
  "Debate comfort",
  "Humour orientation",
  "Self-disclosure",
  "Listening emphasis",
  "Evidence orientation",
  "Abstraction",
  "Ambiguity tolerance",
  "Novelty seeking",
  "Reflective speed",
  "Tradition–change",
  "Individual–community",
  "Practical–theoretical",
  "Structure–flexibility",
  "Consensus–competition",
  "Local–global",
  "Science interest",
  "Technology interest",
  "Culture interest",
  "Philosophy interest",
  "Society interest",
  "Creativity interest",
  "Daily-life interest",
  "Entertainment interest",
  "Session intensity",
  "Session depth",
];

export const columnSets: Record<string, string[]> = {
  content: [
    "title",
    "wording",
    "stableKey",
    "language",
    "lifecycle",
    "version",
    "difficulty",
    "safetyClass",
  ],
  assessment: [
    "semanticVersion",
    "language",
    "lifecycle",
    "expectedItems",
    "algorithmVersion",
    "publishedAt",
  ],
  reports: ["reasonCode", "severity", "status", "createdAt", "caseState", "casePriority"],
  appeals: ["state", "actionType", "submittedAt", "decidedAt", "statement"],
  privacy: [
    "type",
    "status",
    "identityVerificationStatus",
    "requestedAt",
    "dueAt",
    "processorStepCount",
    "failedStepCount",
    "openExceptionCount",
  ],
  holds: ["authorityRef", "status", "scope", "expiresAt", "nextReviewAt"],
  sessions: [
    "deviceDisplayName",
    "platform",
    "appVersion",
    "issuedAt",
    "expiresAt",
    "revokedAt",
    "reuseDetected",
  ],
  configuration: [
    "key",
    "switchName",
    "environment",
    "enabled",
    "active",
    "valueJson",
    "version",
    "updatedAt",
  ],
  audit: ["occurredAt", "action", "objectType", "outcome", "purpose", "actorType"],
  release: ["title", "releaseKey", "evidenceType", "status", "evidenceVersion", "collectedAt"],
};
