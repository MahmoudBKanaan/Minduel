package com.minduel.common.security;

import java.util.Objects;
import java.util.Set;

/** Central deny-by-default BFLA/BOLA decision used before loading a protected object. */
public final class EndpointAuthorizationPolicy {
    private final Set<Rule> rules;

    public EndpointAuthorizationPolicy(Set<Rule> rules) {
        this.rules = Set.copyOf(Objects.requireNonNull(rules, "rules"));
    }

    public Decision decide(String operationId, Principal principal, ObjectRelation relation) {
        if (operationId == null || principal == null || relation == null || !principal.authenticated()) {
            return Decision.UNAUTHENTICATED;
        }
        Rule rule = rules.stream()
                .filter(candidate -> candidate.operationId().equals(operationId))
                .findFirst()
                .orElse(null);
        if (rule == null || !rule.roles().contains(principal.role())) {
            return Decision.FORBIDDEN;
        }
        if (rule.scope() == Scope.OWNED_OBJECT && relation != ObjectRelation.SELF) {
            // Conceal whether another participant's or a nonexistent opaque object exists.
            return Decision.NOT_FOUND;
        }
        return Decision.ALLOWED;
    }

    public enum Role {
        PARTICIPANT,
        SUPPORT,
        MODERATOR,
        PRIVACY_OPERATOR,
        CONTENT_EDITOR,
        ADMINISTRATOR
    }

    public enum Scope {
        ACTOR_ONLY,
        OWNED_OBJECT
    }

    public enum ObjectRelation {
        SELF,
        OTHER,
        NONEXISTENT
    }

    public enum Decision {
        ALLOWED,
        UNAUTHENTICATED,
        FORBIDDEN,
        NOT_FOUND
    }

    public record Principal(boolean authenticated, Role role, String accountId) {
        public Principal {
            if (authenticated) {
                Objects.requireNonNull(role, "role");
                Objects.requireNonNull(accountId, "accountId");
            }
        }
    }

    public record Rule(String operationId, Set<Role> roles, Scope scope) {
        public Rule {
            if (operationId == null || operationId.isBlank()) {
                throw new IllegalArgumentException("operationId required");
            }
            roles = Set.copyOf(Objects.requireNonNull(roles, "roles"));
            Objects.requireNonNull(scope, "scope");
            if (roles.isEmpty()) {
                throw new IllegalArgumentException("At least one role required");
            }
        }
    }
}
