package com.minduel.application.api;

import com.minduel.catalogue.infrastructure.importer.CatalogueImporter;
import com.minduel.catalogue.infrastructure.importer.CatalogueImporter.ImportRequest;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Authoritative validate-only gate; persistence remains a separate audited DRAFT mutation. */
@Validated
@RestController
@RequestMapping("/admin/v1/content/imports")
public class CatalogueImportValidationController {
    private final CatalogueImporter importer;

    public CatalogueImportValidationController(CatalogueImporter importer) {
        this.importer = importer;
    }

    @PostMapping(path = "/validate", consumes = MediaType.APPLICATION_JSON_VALUE)
    public Map<String, Object> validate(
            @RequestHeader(HttpHeaders.CONTENT_TYPE) String contentType,
            @RequestHeader("X-Malware-Scan-Status") @NotBlank @Size(max = 30) String malwareStatus,
            @RequestHeader("X-Licence-Acceptance") @NotBlank @Size(max = 255) String licenceAcceptance,
            @RequestBody byte[] payload) {
        var result = importer.importAtomic(new ImportRequest(contentType, payload, malwareStatus, licenceAcceptance));
        return Map.of(
                "valid", true,
                "catalogueVersionLabel", result.catalogueVersionLabel(),
                "competitions", result.competitionCount(),
                "questions", result.questionCount(),
                "fingerprint", result.contentFingerprint(),
                "lifecycle", "DRAFT");
    }
}
