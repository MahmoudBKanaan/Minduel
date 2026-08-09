import {describe, expect, it} from "vitest";
import {operationDefinitions, type AdminOperationId} from "../api/admin-generated";
import {
  canAccessOperation,
  consoleOperationIds,
  operationIsClassified,
} from "../features/studio/operationAccess";

describe("Management SPA backend operation access", () => {
  it("classifies every generated administrator operation", () => {
    const operations = Object.keys(operationDefinitions) as AdminOperationId[];
    expect(operations.filter((operation) => !operationIsClassified(operation))).toEqual([]);
  });

  it("makes every non-auth-flow operation available to the all-feature administrator", () => {
    const allPermissions = [
      "CONTENT_READ",
      "CONTENT_AUTHOR",
      "CONTENT_APPROVE",
      "CONTENT_PUBLISH",
      "MODERATION_READ",
      "MODERATION_INVESTIGATE",
      "MODERATION_SANCTION",
      "APPEAL_DECIDE",
      "PRIVACY_READ",
      "PRIVACY_WRITE",
      "SUPPORT_READ",
      "SUPPORT_WRITE",
      "CONFIGURATION_READ",
      "CONFIGURATION_WRITE",
      "OPERATIONS_READ",
      "OPERATIONS_WRITE",
      "AUDIT_READ",
      "RELEASE_EVIDENCE_READ",
      "ACCESS_REVIEW_WRITE",
      "RELEASE_EVIDENCE_WRITE",
    ] as const;
    expect(
      consoleOperationIds.filter((operation) => !canAccessOperation(operation, allPermissions)),
    ).toEqual([]);
  });
});
