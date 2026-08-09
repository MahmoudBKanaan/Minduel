package com.minduel.application.api;

import com.minduel.config.AuthenticatedPrincipal;
import com.minduel.config.PrivacyNotificationRuntimeService;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** Authenticated, ownership-checked download for short-lived local privacy exports. */
@RestController
public final class PrivacyExportDownloadController {
    private final PrivacyNotificationRuntimeService exports;

    public PrivacyExportDownloadController(PrivacyNotificationRuntimeService exports) {
        this.exports = exports;
    }

    @GetMapping("/v1/privacy/export/{requestId}/download")
    public ResponseEntity<InputStreamResource> download(
            @PathVariable("requestId") UUID requestId, @AuthenticationPrincipal AuthenticatedPrincipal principal)
            throws IOException {
        Path artifact = exports.ownedExportArtifact(requestId, principal.accountId());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/zip"))
                .contentLength(Files.size(artifact))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("minduel-privacy-export-" + requestId + ".zip")
                                .build()
                                .toString())
                .body(new InputStreamResource(Files.newInputStream(artifact)));
    }
}
