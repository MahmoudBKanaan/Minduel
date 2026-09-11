package com.minduel.battle.api;

import com.minduel.battle.application.AuthenticationFailureException;
import com.minduel.battle.application.ObjectForbiddenException;
import com.minduel.battle.application.StateConflictException;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice(
        assignableTypes = {MediaGrantController.class, BattleSnapshotController.class, HistoryController.class})
public final class BattleApiExceptionHandler {
    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, Object>> bad() {
        return problem(400, "INVALID_REQUEST");
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Map<String, Object>> badType() {
        return problem(400, "INVALID_REQUEST");
    }

    @ExceptionHandler(AuthenticationFailureException.class)
    ResponseEntity<Map<String, Object>> unauthenticated() {
        return problem(401, "AUTHENTICATION_FAILED");
    }

    @ExceptionHandler(ObjectForbiddenException.class)
    ResponseEntity<Map<String, Object>> forbidden() {
        return problem(403, "OBJECT_FORBIDDEN");
    }

    @ExceptionHandler(StateConflictException.class)
    ResponseEntity<Map<String, Object>> conflict() {
        return problem(409, "STATE_CONFLICT");
    }

    @ExceptionHandler(RuntimeException.class)
    ResponseEntity<Map<String, Object>> internal() {
        return problem(500, "INTERNAL_ERROR");
    }

    private static ResponseEntity<Map<String, Object>> problem(int status, String code) {
        String correlationId = UUID.randomUUID().toString();
        return ResponseEntity.status(status)
                .header("X-Correlation-Id", correlationId)
                .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_PROBLEM_JSON_VALUE)
                .body(Map.of(
                        "status",
                        status,
                        "code",
                        code,
                        "detail",
                        status == 500 ? "An internal error occurred" : "Request rejected",
                        "correlationId",
                        correlationId));
    }
}
