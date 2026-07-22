package com.minduel.common.security;

import static com.minduel.common.security.EndpointAuthorizationPolicy.Decision.ALLOWED;
import static com.minduel.common.security.EndpointAuthorizationPolicy.Decision.FORBIDDEN;
import static com.minduel.common.security.EndpointAuthorizationPolicy.Decision.NOT_FOUND;
import static com.minduel.common.security.EndpointAuthorizationPolicy.Decision.UNAUTHENTICATED;
import static com.minduel.common.security.EndpointAuthorizationPolicy.ObjectRelation.NONEXISTENT;
import static com.minduel.common.security.EndpointAuthorizationPolicy.ObjectRelation.OTHER;
import static com.minduel.common.security.EndpointAuthorizationPolicy.ObjectRelation.SELF;
import static com.minduel.common.security.EndpointAuthorizationPolicy.Role.PARTICIPANT;
import static com.minduel.common.security.EndpointAuthorizationPolicy.Scope.ACTOR_ONLY;
import static com.minduel.common.security.EndpointAuthorizationPolicy.Scope.OWNED_OBJECT;
import static org.junit.jupiter.api.Assertions.assertEquals;

import com.minduel.common.security.EndpointAuthorizationPolicy.Decision;
import com.minduel.common.security.EndpointAuthorizationPolicy.ObjectRelation;
import com.minduel.common.security.EndpointAuthorizationPolicy.Principal;
import com.minduel.common.security.EndpointAuthorizationPolicy.Role;
import com.minduel.common.security.EndpointAuthorizationPolicy.Rule;
import com.minduel.common.security.EndpointAuthorizationPolicy.Scope;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

/**
 * Generated BOLA/BFLA matrix for every protected participant operation in minduel-v1.yaml. Additions
 * to the API contract must add a corresponding operation here in the same change.
 */
final class GeneratedBolaBflaAuthorizationTest {
    private static final List<ProtectedOperation> OPERATIONS = List.of(
            actor("Logout"),
            actor("ListSessions"),
            owned("DeleteSession"),
            actor("ListPolicies"),
            actor("RecordConsent"),
            actor("GetProfile"),
            actor("PatchProfile"),
            actor("CreateBlock"),
            owned("DeleteBlock"),
            actor("GetAssessment"),
            owned("SaveAssessmentResponse"),
            actor("CompleteAssessment"),
            actor("GetAffinitySummary"),
            actor("ListCompetitions"),
            owned("GetCompetition"),
            actor("JoinRandomQueue"),
            actor("JoinCompetitionQueue"),
            actor("CancelQueue"),
            owned("AcceptMatch"),
            owned("GetMediaGrant"),
            owned("GetBattleSnapshot"),
            actor("GetHistory"),
            owned("CreateReport"),
            owned("CreateAppeal"),
            actor("GetExportStatus"),
            actor("RequestExport"),
            actor("GetDeletionStatus"),
            actor("RequestDeletion"),
            actor("GetNotificationPreferences"),
            actor("PatchNotificationPreferences"),
            actor("RegisterPushToken"),
            owned("DeletePushToken"));

    private static final EndpointAuthorizationPolicy POLICY = new EndpointAuthorizationPolicy(OPERATIONS.stream()
            .map(operation -> new Rule(operation.operationId(), Set.of(PARTICIPANT), operation.scope()))
            .collect(java.util.stream.Collectors.toSet()));

    @TestFactory
    Stream<DynamicTest> everyRoleAndAccountRelationAttemptsEveryProtectedOperation() {
        return OPERATIONS.stream()
                .flatMap(operation -> principals().flatMap(principal -> Stream.of(SELF, OTHER, NONEXISTENT)
                        .map(relation -> DynamicTest.dynamicTest(
                                operation.operationId() + " / " + principalName(principal) + " / " + relation,
                                () -> assertEquals(
                                        expected(operation.scope(), principal, relation),
                                        POLICY.decide(operation.operationId(), principal, relation))))));
    }

    @TestFactory
    Stream<DynamicTest> unknownOperationsAreDeniedForEveryRole() {
        return principals()
                .map(principal -> DynamicTest.dynamicTest(
                        "unknown / " + principalName(principal),
                        () -> assertEquals(
                                principal.authenticated() ? FORBIDDEN : UNAUTHENTICATED,
                                POLICY.decide("UnregisteredOperation", principal, SELF))));
    }

    private static Decision expected(Scope scope, Principal principal, ObjectRelation relation) {
        if (!principal.authenticated()) {
            return UNAUTHENTICATED;
        }
        if (principal.role() != PARTICIPANT) {
            return FORBIDDEN;
        }
        return scope == OWNED_OBJECT && relation != SELF ? NOT_FOUND : ALLOWED;
    }

    private static Stream<Principal> principals() {
        return Stream.concat(
                Stream.of(new Principal(false, null, null)),
                Stream.of(Role.values())
                        .map(role -> new Principal(true, role, role.name().toLowerCase())));
    }

    private static String principalName(Principal principal) {
        return principal.authenticated() ? principal.role().name() : "ANONYMOUS";
    }

    private static ProtectedOperation actor(String operationId) {
        return new ProtectedOperation(operationId, ACTOR_ONLY);
    }

    private static ProtectedOperation owned(String operationId) {
        return new ProtectedOperation(operationId, OWNED_OBJECT);
    }

    private record ProtectedOperation(String operationId, Scope scope) {}
}
