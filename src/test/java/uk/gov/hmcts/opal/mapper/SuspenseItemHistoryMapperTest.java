package uk.gov.hmcts.opal.mapper;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.projection.SpelAwareProxyProjectionFactory;
import uk.gov.hmcts.opal.entity.projection.SuspenseTransactionHistoryProjection;
import uk.gov.hmcts.opal.generated.model.AutoPaymentDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.ManualPaymentCourtFeeDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.ManualPaymentPayerDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.ManualPaymentUnidentifiedDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.PayerDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.PayerDetailsCommonStrict.PayerTypeEnum;

class SuspenseItemHistoryMapperTest {

    private final SuspenseItemHistoryMapper mapper = new SuspenseItemHistoryMapper();

    @Nested
    class ToSuspenseTransaction {

        @ParameterizedTest
        @CsvSource({"OF, Individual", "FA, Organisation", "MS, Individual"})
        void whenManualPayment_mapsDurablePayer_happyPath(String code, String payerType) {
            Map<String, Object> values = payment(code, false);
            values.put("payerType", payerType);
            values.put("payerName", "Synthetic Payer");
            values.put("payerAddress", "Synthetic address");
            ManualPaymentPayerDetailsCommonStrict details = assertInstanceOf(
                ManualPaymentPayerDetailsCommonStrict.class,
                mapper.toSuspenseTransaction(row(values)).getDetails().orElse(null));

            PayerDetailsCommonStrict payer = details.getPayerDetails().get();

            assertAll(
                () -> assertEquals(PayerTypeEnum.fromValue(payerType), payer.getPayerType()),
                () -> assertEquals("Synthetic Payer", payer.getPayerName().orElse(null)),
                () -> assertEquals("Synthetic address", payer.getPayerAddress().orElse(null)),
                () -> assertEquals("NC", details.getPaymentDetails().getPaymentMethod().getValue()),
                () -> assertEquals("REFERENCE", details.getPaymentDetails().getPaymentReference().orElse(null))
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {"CF", "OC"})
        void whenCourtFee_mapsDurablePayer_happyPath(String code) {
            Map<String, Object> values = payment(code, false);
            values.put("courtFeeCode", "FEE");
            values.put("payerType", "Organisation");
            values.put("payerName", "Synthetic Organisation");
            ManualPaymentCourtFeeDetailsCommonStrict details = assertInstanceOf(
                ManualPaymentCourtFeeDetailsCommonStrict.class,
                mapper.toSuspenseTransaction(row(values)).getDetails().orElse(null));

            assertAll(
                () -> assertEquals("FEE", details.getCourtFeeCode()),
                () -> assertEquals("Synthetic Organisation", details.getPayerDetails().getPayerName().orElse(null))
            );
        }

        @Test
        void whenUnidentifiedManualPayment_doesNotRequirePayer_happyPath() {
            Map<String, Object> values = payment("UN", false);
            values.put("relevantDetails", "Unidentified reference");
            values.put("originatorReference", "Does not select automatic details for a manual snapshot");
            ManualPaymentUnidentifiedDetailsCommonStrict details = assertInstanceOf(
                ManualPaymentUnidentifiedDetailsCommonStrict.class,
                mapper.toSuspenseTransaction(row(values)).getDetails().orElse(null));

            assertAll(
                () -> assertEquals("Unidentified reference", details.getRelevantDetails().orElse(null)),
                () -> assertEquals("REFERENCE", details.getPaymentDetails().getPaymentReference().orElse(null))
            );
        }

        @ParameterizedTest
        @ValueSource(strings = {"UN", "OF"})
        void whenAutomaticPayment_mapsSnapshotSource_happyPath(String code) {
            Map<String, Object> values = payment(code, true);
            values.put("originatorReference", "ORIGINATOR");
            values.put("defendantAccountNumber", "12345678");
            AutoPaymentDetailsCommonStrict details = assertInstanceOf(AutoPaymentDetailsCommonStrict.class,
                mapper.toSuspenseTransaction(row(values)).getDetails().orElse(null));

            assertAll(
                () -> assertEquals("NATWEST", details.getPaymentSource().orElse(null)),
                () -> assertEquals("UN".equals(code) ? "ORIGINATOR" : null,
                    details.getOriginatorReference().orElse(null)),
                () -> assertEquals("OF".equals(code) ? 12345678L : null,
                    details.getDefendantAccountNumber().orElse(null))
            );
        }

        @Test
        void whenAutomaticAccountMissing_doesNotInventNumber_happyPath() {
            AutoPaymentDetailsCommonStrict details = assertInstanceOf(AutoPaymentDetailsCommonStrict.class,
                mapper.toSuspenseTransaction(row(payment("OF", true))).getDetails().orElse(null));

            assertNull(details.getDefendantAccountNumber().orElse(null));
        }

        @ParameterizedTest
        @ValueSource(strings = {"OF", "FA", "MS"})
        void whenPayerMissing_preservesPaymentDetails_happyPath(String code) {
            ManualPaymentPayerDetailsCommonStrict details = assertInstanceOf(
                ManualPaymentPayerDetailsCommonStrict.class,
                mapper.toSuspenseTransaction(row(payment(code, false))).getDetails().orElse(null));

            assertAll(
                () -> assertNull(details.getPayerDetails().orElse(null)),
                () -> assertEquals("REFERENCE", details.getPaymentDetails().getPaymentReference().orElse(null))
            );
        }
    }

    private static Map<String, Object> payment(String code, boolean automatic) {
        Map<String, Object> values = new HashMap<>();
        values.put("transactionId", 11367L);
        values.put("transactionType", code);
        values.put("suspenseItemType", code);
        values.put("amount", new BigDecimal("12.34"));
        values.put("postedDate", LocalDateTime.of(2026, 12, 1, 12, 0));
        values.put("paymentMetadata", true);
        values.put("autoPayment", automatic);
        values.put("paymentMethod", "NC");
        values.put("paymentReference", "REFERENCE");
        values.put("paymentSource", "NATWEST");
        return values;
    }

    private static SuspenseTransactionHistoryProjection row(Map<String, Object> values) {
        return new SpelAwareProxyProjectionFactory()
            .createProjection(SuspenseTransactionHistoryProjection.class, values);
    }
}
