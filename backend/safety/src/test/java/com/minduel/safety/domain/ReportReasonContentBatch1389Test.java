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

@DisplayName("1389–1393 report reason content batch")
final class ReportReasonContentBatch1389Test {

    @Test
    void backendEnumContainsBatchReasonsPendingTsApproval() {
        List<ReportReason> batch = ReportReason.contentBatch1389To1393();
        assertEquals(
                List.of(
                        ReportReason.SPAM,
                        ReportReason.IMPERSONATION,
                        ReportReason.SELF_HARM_RISK,
                        ReportReason.ILLEGAL_ACTIVITY,
                        ReportReason.OTHER),
                batch);
        for (ReportReason reason : batch) {
            assertEquals(
                    ProductionActivationStatus.PENDING_TRUST_AND_SAFETY_APPROVAL,
                    reason.productionActivationStatus());
            assertTrue(reason.englishLocalisationKey().startsWith("safety.report.reason.en."));
            assertTrue(reason.arabicLocalisationKey().startsWith("safety.report.reason.ar."));
        }
        assertEquals(10, ReportReason.fullCatalogue().size());
    }

    @Test
    void classpathCatalogueDocumentsTsApprovalGate() throws Exception {
        String json = readClasspath("i18n/report-reasons-batch-1389-1393.json");
        assertTrue(json.contains("PENDING_TRUST_AND_SAFETY_APPROVAL"));
        assertTrue(json.contains("SPAM"));
        assertTrue(json.contains("IMPERSONATION"));
        assertTrue(json.contains("SELF_HARM_RISK"));
        assertTrue(json.contains("ILLEGAL_ACTIVITY"));
        assertTrue(json.contains("OTHER"));
        assertTrue(json.contains("Spam"));
        assertTrue(json.contains("انتحال شخصية"));
    }

    @Test
    void openApiIncludesFullReasonCatalogue() throws Exception {
        String openapi = readProjectFile("contracts/openapi/minduel-v1.yaml");
        for (String code : List.of(
                "SPAM", "IMPERSONATION", "SELF_HARM_RISK", "ILLEGAL_ACTIVITY", "OTHER")) {
            assertTrue(openapi.contains(code), code);
        }
        assertTrue(openapi.contains("1384-1393-full-catalogue"));
    }

    private static String readClasspath(String resource) throws Exception {
        try (var in = ReportReasonContentBatch1389Test.class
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
