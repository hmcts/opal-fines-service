package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.documents.model.Account;
import uk.gov.hmcts.opal.entity.AccountTransferEntity;
import uk.gov.hmcts.opal.entity.debtordetail.Language;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.testdata.BusinessUnitTestData;
import uk.gov.hmcts.opal.testdata.DebtorDetailTestData;
import uk.gov.hmcts.opal.testdata.DefendantAccountTestData;

class DocumentAccountMapperTest {

    private final DocumentAccountMapper mapper = Mappers.getMapper(DocumentAccountMapper.class);

    @Test
    void toAccount_mapsDefendantAccountAndDebtorDetails() {
        LocalDate suspendedDate = LocalDate.of(2026, 4, 10);
        LocalDate hearingDate = LocalDate.of(2026, 3, 1);
        DefendantAccountEntity source = DefendantAccountTestData.builder()
            .businessUnit(BusinessUnitTestData.builder().accountNumberSuffix("AB").build())
            .accountNumber("00000123")
            .accountBalance(new BigDecimal("99.00"))
            .accountNote1("Test note 1")
            .accountNote2("Test note 2")
            .accountNote3("Test note 3")
            .suspendedCommittalDate(suspendedDate)
            .imposedHearingDate(hearingDate)
            .prosecutorCaseReference("TEST-REF")
            .amountImposed(new BigDecimal("120.50"))
            .amountPaid(new BigDecimal("20.25"))
            .build();

        assertThat(mapper.toAccount(source, DebtorDetailTestData.builder()
            .documentLanguage(Language.WELSH_AND_ENGLISH).hearingLanguage(Language.ENGLISH).build()))
            .isEqualTo(Account.builder()
                .buId((short) 55).buName("Creditor unit").buCode("CU")
                .accountNumber("00000123").accountNumberSuffix("AB")
                .balance(new BigDecimal("99.00"))
                .notes1("Test note 1").notes2("Test note 2").notes3("Test note 3")
                .suspendedCommittalDate(suspendedDate).imposedHearingDate(hearingDate)
                .prosecutorCaseReference("TEST-REF")
                .amountImposed(new BigDecimal("120.50")).amountPaid(new BigDecimal("20.25"))
                .documentLanguagePreference("CY").documentHearingPreference("EN")
                .build());
    }

    @ParameterizedTest
    @EnumSource(Language.class)
    void toAccount_mapsLanguageCodes(Language language) {
        Account mapped = mapper.toAccount(null, DebtorDetailTestData.builder()
            .documentLanguage(language).hearingLanguage(language).build());

        String expected = language == Language.ENGLISH ? "EN" : "CY";
        assertThat(mapped.getDocumentLanguagePreference()).isEqualTo(expected);
        assertThat(mapped.getDocumentHearingPreference()).isEqualTo(expected);
    }

    @Test
    void toAccount_preservesMissingOptionalValues() {
        Account mapped = mapper.toAccount(DefendantAccountEntity.builder().accountNumber("00000123").build(), null);

        assertThat(mapped).isEqualTo(Account.builder().accountNumber("00000123").build());
    }

    @Test
    void toAccount_handlesMissingLanguages() {
        assertThat(mapper.toAccount(null, DebtorDetailTestData.builder().build())).isEqualTo(new Account());
    }

    @Test
    void toAccount_usesLatestInitiatedDateRegardlessOfTransferOrder() {
        DefendantAccountEntity source = DefendantAccountTestData.builder()
            .accountTransfers(List.of(
                AccountTransferEntity.builder().initiatedDate(LocalDateTime.of(2026, 4, 1, 12, 0)).build(),
                AccountTransferEntity.builder().initiatedDate(LocalDateTime.of(2026, 5, 2, 9, 30)).build(),
                AccountTransferEntity.builder().build(),
                AccountTransferEntity.builder().initiatedDate(LocalDateTime.of(2026, 4, 20, 18, 0)).build()))
            .build();

        assertThat(mapper.toAccount(source, null).getDateOfTransfer()).isEqualTo(LocalDate.of(2026, 5, 2));
    }

    @ParameterizedTest
    @NullAndEmptySource
    void toAccount_leavesDateOfTransferEmptyWhenTransfersAreAbsent(List<AccountTransferEntity> transfers) {
        DefendantAccountEntity source = DefendantAccountTestData.builder().accountTransfers(transfers).build();

        assertThat(mapper.toAccount(source, null).getDateOfTransfer()).isNull();
    }

    @Test
    void toAccount_leavesDateOfTransferEmptyWhenTransfersHaveNoInitiatedDate() {
        DefendantAccountEntity source = DefendantAccountTestData.builder()
            .accountTransfers(List.of(AccountTransferEntity.builder().build())).build();

        assertThat(mapper.toAccount(source, null).getDateOfTransfer()).isNull();
    }

    @Test
    void toAccount_returnsNullWhenBothSourcesAreNull() {
        assertThat(mapper.toAccount(null, null)).isNull();
    }
}
