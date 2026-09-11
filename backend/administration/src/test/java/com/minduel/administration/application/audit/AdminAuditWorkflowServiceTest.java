package com.minduel.administration.application.audit;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AdminAuditWorkflowServiceTest {
    @ParameterizedTest
    @ValueSource(strings = {"=2+2", "+cmd", "-1+1", "@SUM(A1:A2)", "  =hidden", "\tformula"})
    void csvCellsNeutralizeSpreadsheetFormulaPrefixes(String dangerousValue) {
        assertThat(AdminAuditWorkflowService.safeCsvCell(dangerousValue)).startsWith("\"'");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ordinary", "123", "safe@example.test"})
    void csvCellsDoNotAlterOrdinaryValues(String ordinaryValue) {
        assertThat(AdminAuditWorkflowService.safeCsvCell(ordinaryValue)).isEqualTo('"' + ordinaryValue + '"');
    }
}
