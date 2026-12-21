package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.testdata.BusinessUnitTestData;
import uk.gov.hmcts.opal.testdata.CreditorAccountTestData;
import uk.gov.hmcts.opal.testdata.DefendantAccountTestData;
import uk.gov.hmcts.opal.testdata.ImpositionTestData;

class DocumentAccountMapperTest {

    private final DocumentAccountMapper mapper = Mappers.getMapper(DocumentAccountMapper.class);

    @Test
    void toAccount_mapsCreditorAccountAndImpositionAmounts() {
        ImpositionEntity source = ImpositionTestData.builder()
            .creditorAccount(CreditorAccountTestData.builder()
                .accountNumber("CR123")
                .businessUnit(BusinessUnitTestData.builder()
                    .build())
                .build())
            .defendantAccount(DefendantAccountTestData.builder()
                .accountBalance(new BigDecimal("999.00"))
                .accountNote1("Not a creditor note")
                .build())
            .imposedAmount(new BigDecimal("-120.50"))
            .paidAmount(new BigDecimal("20.25"))
            .build();

        assertThat(mapper.toAccount(source)).isEqualTo(Account.builder()
            .buId((short) 55)
            .buName("Creditor unit")
            .buCode("CU")
            .number("CR123")
            .amountImposed(new BigDecimal("-120.50"))
            .amountPaid(new BigDecimal("20.25"))
            .balance(new BigDecimal("-100.25"))
            .build());
    }

    @ParameterizedTest
    @CsvSource({"-100.00, 100.00, -100.00, 100.00, 0.00", "-100.00, , -100.00, 0, -100.00",
        ", 25.00, 0, 25.00, 25.00", ", , 0, 0, 0"})
    void toAccount_defaultsMissingAmountsToZero(BigDecimal imposed, BigDecimal paid, BigDecimal expectedImposed,
        BigDecimal expectedPaid, BigDecimal balance) {
        Account mapped = mapper.toAccount(ImpositionTestData.builder()
            .imposedAmount(imposed)
            .paidAmount(paid)
            .build());

        assertThat(mapped.getAmountImposed()).isEqualByComparingTo(expectedImposed);
        assertThat(mapped.getAmountPaid()).isEqualByComparingTo(expectedPaid);
        assertThat(mapped.getBalance()).isEqualByComparingTo(balance);
    }

    @Test
    void toAccount_handlesMissingCreditorBusinessUnit() {
        Account mapped = mapper.toAccount(ImpositionTestData.builder()
            .creditorAccount(CreditorAccountTestData.builder()
                .accountNumber("CR123")
                .build())
            .build());

        assertThat(mapped).isEqualTo(Account.builder()
            .number("CR123")
            .balance(new BigDecimal("-75.00"))
            .amountImposed(new BigDecimal("-100.00"))
            .amountPaid(new BigDecimal("25.00"))
            .build());
    }

    @Test
    void toAccount_returnsNullForNullSource() {
        assertThat(mapper.toAccount(null)).isNull();
    }
}
