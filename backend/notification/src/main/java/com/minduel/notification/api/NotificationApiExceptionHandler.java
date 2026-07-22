package com.minduel.notification.api;
import com.minduel.notification.application.*; import java.util.Map; import java.util.UUID; import org.springframework.http.*; import org.springframework.web.bind.annotation.*;
@RestControllerAdvice(assignableTypes={NotificationPreferenceController.class,PushTokenController.class})
public final class NotificationApiExceptionHandler{
 @ExceptionHandler(IllegalArgumentException.class)ResponseEntity<Map<String,Object>>bad(){return p(400,"INVALID_REQUEST");}
 @ExceptionHandler(AuthenticationFailureException.class)ResponseEntity<Map<String,Object>>auth(){return p(401,"AUTHENTICATION_FAILED");}
 @ExceptionHandler(ObjectForbiddenException.class)ResponseEntity<Map<String,Object>>forbidden(){return p(403,"OBJECT_FORBIDDEN");}
 @ExceptionHandler(StateConflictException.class)ResponseEntity<Map<String,Object>>conflict(){return p(409,"STATE_CONFLICT");}
 @ExceptionHandler(RuntimeException.class)ResponseEntity<Map<String,Object>>internal(){return p(500,"INTERNAL_ERROR");}
 private static ResponseEntity<Map<String,Object>>p(int s,String code){String c=UUID.randomUUID().toString();return ResponseEntity.status(s).header("X-Correlation-Id",c).header(HttpHeaders.CONTENT_TYPE,MediaType.APPLICATION_PROBLEM_JSON_VALUE).body(Map.of("status",s,"code",code,"detail",s==500?"An internal error occurred":"Request rejected","correlationId",c));}}
