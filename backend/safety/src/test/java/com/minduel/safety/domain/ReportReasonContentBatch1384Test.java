package com.minduel.safety.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.safety.domain.ReportReason.ProductionActivationStatus;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("1384–1388 report reason content batch")
final class ReportReasonContentBatch1384Test {

    @Test
    void backendEnumContainsBatchReasonsPendingTsApproval() {
        List<ReportReason> batch = ReportReason.contentBatch1384To1388();
        assertEquals(
                List.of(
                        ReportReason.HARASSMENT,
                        ReportReason.HATE,
                        ReportReason.THREAT,
                        ReportReason.SEXUAL_CONTENT,
                        ReportReason.PERSONAL_DATA),
                batch);
        for (ReportReason reason : batch) {
            assertEquals(
                    ProductionActivationStatus.PENDING_TRUST_AND_SAFETY_APPROVAL,
                    reason.productionActivationStatus());
            assertTrue(reason.englishLocalisationKey().startsWith("safety.report.reason.en."));
            assertTrue(reason.arabicLocalisationKey().startsWith("safety.report.reason.ar."));
        }
    }

    @Test
    void classpathCatalogueDocumentsTsApprovalGate() throws Exception {
        String json = readClasspath("i18n/report-reasons-batch-1384-1388.json");
        assertTrue(json.contains("PENDING_TRUST_AND_SAFETY_APPROVAL"));
        assertTrue(json.contains("HARASSMENT"));
        assertTrue(json.contains("HATE"));
        assertTrue(json.contains("THREAT"));
        assertTrue(json.contains("SEXUAL_CONTENT"));
        assertTrue(json.contains("PERSONAL_DATA"));
        assertTrue(json.contains("Harassment"));
        assertTrue(json.contains("تحرش"));
    }

    @Test
    void openApiDefinesReportReasonCodeEnum() throws Exception {
        String openapi = readProjectFile("contracts/openapi/minduel-v1.yaml");
        assertTrue(openapi.contains("ReportReasonCode"));
        assertTrue(openapi.contains("HARASSMENT"));
        assertTrue(openapi.contains("HATE"));
        assertTrue(openapi.contains("THREAT"));
        assertTrue(openapi.contains("SEXUAL_CONTENT"));
        assertTrue(openapi.contains("PERSONAL_DATA"));
        assertTrue(openapi.contains("PENDING_TRUST_AND_SAFETY_APPROVAL"));
    }

    private static String readClasspath(String resource) throws Exception {
        try (var in = ReportReasonContentBatch1384Test.class
                .getClassLoader()
                .getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("missing " + resource);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static String readProjectFile(String relative) throws Exception {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 10 && current != null; i++) {
            Path candidate = current.resolve(relative);
            if (Files.isRegularFile(candidate)) {
                return Files.readString(candidate, StandardCharsets.UTF_8);
            }
            Path minduel = current.resolve("minduel").resolve(relative);
            if (Files.isRegularFile(minduel)) {
                return Files.readString(minduel, StandardCharsets.UTF_8);
            }
            current = current.getParent();
        }
        throw new IllegalStateException("not found: " + relative);
    }
}
