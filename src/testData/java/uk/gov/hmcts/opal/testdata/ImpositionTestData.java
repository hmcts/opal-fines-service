package uk.gov.hmcts.opal.testdata;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;

/**
 * Builds ImpositionEntity test data for unit and integration tests.
 */
public final class ImpositionTestData {

    private ImpositionTestData() {
    }

    public static ImpositionEntity.ImpositionEntityBuilder<?, ?> builder() {
        return ImpositionEntity.builder()
            .imposedDate(LocalDateTime.of(2026, 4, 16, 9, 30, 45))
            .imposedAmount(new BigDecimal("-100.00"))
            .paidAmount(new BigDecimal("25.00"))
            .offenceCode("STORED")
            .offenceTitle("Stored offence")
            .impositionId(TestData.DATABASE_INSERTS_ENABLED ? null : 123L);
    }
}
