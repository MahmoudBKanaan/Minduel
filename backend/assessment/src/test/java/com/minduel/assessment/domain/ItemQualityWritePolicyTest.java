package com.minduel.assessment.domain;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.minduel.assessment.domain.ItemQualityWritePolicy.ItemQualityMutationForbiddenException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Ticket 2370: prohibit manual production item-quality edits. */
final class ItemQualityWritePolicyTest {

    @Test
    void allowsControlledImportOnDraft() {
        assertDoesNotThrow(() -> ItemQualityWritePolicy.assertMayWriteItemQuality(
                "DRAFT", ItemQualityWritePolicy.CONTROLLED_CALIBRATION_IMPORT));
        assertDoesNotThrow(() -> ItemQualityWritePolicy.assertMayWriteItemQuality(
                "IN_REVIEW", ItemQualityWritePolicy.CONTROLLED_CALIBRATION_IMPORT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"APPROVED", "ACTIVE", "SUSPENDED", "RETIRED"})
    void rejectsControlledImportOnImmutableLifecycles(String lifecycle) {
        ItemQualityMutationForbiddenException ex = assertThrows(
                ItemQualityMutationForbiddenException.class,
                () -> ItemQualityWritePolicy.assertMayWriteItemQuality(
                        lifecycle, ItemQualityWritePolicy.CONTROLLED_CALIBRATION_IMPORT));
        assertTrue(ex.getMessage().toLowerCase().contains("cannot be edited")
                || ex.getMessage().toLowerCase().contains("lifecycle"));
    }

    @Test
    void rejectsManualAdminOrSqlChannelEvenOnDraft() {
        ItemQualityMutationForbiddenException ex = assertThrows(
                ItemQualityMutationForbiddenException.class,
                () -> ItemQualityWritePolicy.assertMayWriteItemQuality("DRAFT", "admin_ui_manual"));
        assertTrue(ex.getMessage().contains("controlled_calibration_import"));
        assertTrue(ex.getMessage().toLowerCase().contains("manual"));
    }

    @Test
    void rejectsCoefficientDocumentWithManualProductionEdit() {
        assertThrows(
                ItemQualityMutationForbiddenException.class,
                () -> ItemQualityWritePolicy.assertCoefficientDocumentPolicy(
                        true, ItemQualityWritePolicy.CONTROLLED_CALIBRATION_IMPORT));
        assertThrows(
                ItemQualityMutationForbiddenException.class,
                () -> ItemQualityWritePolicy.assertCoefficientDocumentPolicy(false, "spreadsheet_upload"));
        assertDoesNotThrow(() -> ItemQualityWritePolicy.assertCoefficientDocumentPolicy(
                false, ItemQualityWritePolicy.CONTROLLED_CALIBRATION_IMPORT));
    }
}
