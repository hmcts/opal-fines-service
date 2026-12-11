package uk.gov.hmcts.opal.controllers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import jdk.jfr.Description;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import uk.gov.hmcts.opal.dto.VersionedResponse;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommon;
import uk.gov.hmcts.opal.generated.model.AdjustmentDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.BusinessUnitSummaryLiteCommon;
import uk.gov.hmcts.opal.generated.model.CreditorAccountTypeReferenceCommon;
import uk.gov.hmcts.opal.generated.model.CreditorSummaryCommon;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.generated.model.NoteCommon.NoteTypeEnum;
import uk.gov.hmcts.opal.generated.model.NoteCommon.RecordTypeEnum;
import uk.gov.hmcts.opal.generated.model.PostedDetailsCommon;
import uk.gov.hmcts.opal.generated.model.SuspenseHistoryIndividualDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.SuspenseHistoryPartyDetailsCommonStrict;
import uk.gov.hmcts.opal.generated.model.SuspenseItemHistoryCommonStrict;
import uk.gov.hmcts.opal.generated.model.SuspenseItemSummaryCommonStrict;
import uk.gov.hmcts.opal.generated.model.SuspenseItemTypeCommonStrict;
import uk.gov.hmcts.opal.generated.model.SuspenseNoteCommonStrict;
import uk.gov.hmcts.opal.generated.model.SuspenseTransactionCommonStrict;
import uk.gov.hmcts.opal.generated.model.TransactionTypeCodeCommonStrict;
import uk.gov.hmcts.opal.generated.model.TransactionTypeCommonStrict;
import uk.gov.hmcts.opal.service.SuspenseAccountsHistoryService;
import uk.gov.hmcts.opal.service.SuspenseAccountsSummaryService;

@ExtendWith(MockitoExtension.class)
public class SuspenseAccountsApiControllerTest {

    @Mock
    private SuspenseAccountsSummaryService suspenseAccountsSummaryService;

    @Mock
    private SuspenseAccountsHistoryService suspenseAccountsHistoryService;

    @InjectMocks
    private SuspenseAccountsApiController suspenseAccountsApiController;

    @ParameterizedTest
    @ValueSource(longs = { 0L, 7L, Long.MAX_VALUE })
    void getSummary_returnsVersionEtag(long version) {
        //  Set up test data
        SuspenseItemSummaryCommonStrict itemSummary = SuspenseItemSummaryCommonStrict
            .builder()
            .businessUnitDetails(BusinessUnitSummaryLiteCommon.builder()
                .businessUnitId((short) 123)
                .businessUnitName("Test Business Unit")
                .build())
            .suspenseItemId(123L)
            .suspenseItemNumber("123")
            .createdDate(LocalDateTime.of(2026, 11, 3, 0, 0))
            .suspenseItemType(SuspenseItemTypeCommonStrict
                .builder()
                .itemType("CC")
                .itemTypeDisplayName("Cancelled cheque (Fines)")
                .build())
            .balance("100.0")
            .build();

        //  Mock the service
        when(suspenseAccountsSummaryService.getSuspenseAccountsSummary(any(), any())).thenReturn(
            new VersionedResponse<>(itemSummary, version));

        //  Call the method under test
        ResponseEntity<SuspenseItemSummaryCommonStrict> response =
            suspenseAccountsApiController.getSuspenseItemSummary((short) 122, 123L);

        //  Assert the result
        assertEquals(itemSummary, response.getBody());
        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals("\"" + version + "\"", response.getHeaders().getETag());
        verify(suspenseAccountsSummaryService).getSuspenseAccountsSummary((short) 122, BigInteger.valueOf(123));

        assertNotNull(response.getBody());
        assertNotNull(response.getBody().getSuspenseItemId());
        assertNotNull(response.getBody().getBusinessUnitDetails());
        assertNotNull(itemSummary.getBusinessUnitDetails());
        assertNotNull(itemSummary.getBusinessUnitDetails().getBusinessUnitId());

        assertNotNull(response.getBody().getBusinessUnitDetails().getBusinessUnitName());
        assertNotNull(itemSummary.getBusinessUnitDetails().getBusinessUnitName());

        assertEquals(itemSummary.getBusinessUnitDetails().getBusinessUnitId(),
            response.getBody().getBusinessUnitDetails().getBusinessUnitId());
        assertEquals(itemSummary.getBusinessUnitDetails().getBusinessUnitName(),
            response.getBody().getBusinessUnitDetails().getBusinessUnitName());
        assertEquals(itemSummary.getSuspenseItemId(), response.getBody().getSuspenseItemId());
        assertEquals(itemSummary.getSuspenseItemNumber(), response.getBody().getSuspenseItemNumber());
        assertEquals(itemSummary.getCreatedDate(), response.getBody().getCreatedDate());
        assertEquals(itemSummary.getSuspenseItemType(), response.getBody().getSuspenseItemType());
        assertEquals(itemSummary.getBalance(), response.getBody().getBalance());
    }

    @Test
    void getSummary_returnsEmptySummaryForMissingItem() {
        when(suspenseAccountsSummaryService.getSuspenseAccountsSummary((short) 123, BigInteger.valueOf(12345)))
            .thenReturn(null);

        SuspenseItemSummaryCommonStrict expected = SuspenseItemSummaryCommonStrict.builder().build();
        ResponseEntity<SuspenseItemSummaryCommonStrict> response =
            suspenseAccountsApiController.getSuspenseItemSummary((short) 123, 12345L);

        assertEquals(expected, response.getBody());
    }

    @Test
    void getHistory_returnsServiceResponse() {
        SuspenseItemHistoryCommonStrict history = new SuspenseItemHistoryCommonStrict()
            .businessUnitId(123)
            .suspenseItemId(1L);
        when(suspenseAccountsHistoryService.getSuspenseItemHistory((short) 123, 12345L)).thenReturn(history);

        ResponseEntity<SuspenseItemHistoryCommonStrict> response =
            suspenseAccountsApiController.getSuspenseItemHistory((short) 123, 12345L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(history, response.getBody());
        verify(suspenseAccountsHistoryService).getSuspenseItemHistory((short) 123, 12345L);
    }

    @Test
    public void testGetSuspenseAccountItemHistoryAndTransactions() throws Exception {
        SuspenseItemHistoryCommonStrict itemHistory = SuspenseItemHistoryCommonStrict
            .builder()
            .businessUnitId(1)
            .suspenseItemId(1L)
            .suspenseNotes(Collections.singletonList(
                SuspenseNoteCommonStrict
                    .builder()
                    .note(NoteCommon
                        .builder()
                        .recordType(RecordTypeEnum.SUSPENSE_ITEMS)
                        .noteText("Test Note")
                        .noteType(NoteTypeEnum.AA)
                        .build())
                    .build()))
            .suspenseTransactions(List.of(
                SuspenseTransactionCommonStrict
                    .builder()
                    .transactionId(1L)
                    .transactionType(TransactionTypeCommonStrict
                        .builder()
                        .transactionTypeCode(TransactionTypeCodeCommonStrict.CC)
                        .transactionTypeDisplayName("Cheque")
                        .build())
                    .amount(BigDecimal.valueOf(100))
                    .details(AdjustmentDetailsCommonStrict
                        .builder()
                        .impositionId(1L)
                        .defendantAccountNumber(12345678L)
                        .defendantName(new SuspenseHistoryPartyDetailsCommonStrict().organisationFlag(false)
                            .individualDetails(new SuspenseHistoryIndividualDetailsCommonStrict().surname("Defendant")))
                        .creditorSummary(new CreditorSummaryCommon().creditorAccountId(1L)
                            .creditorAccountTypeReference(new CreditorAccountTypeReferenceCommon()
                                .creditorAccountType(CreditorAccountTypeReferenceCommon.CreditorAccountTypeEnum.MN)))
                        .creditorAddress(AddressDetailsCommon
                            .builder()
                            .addressLine1("123 Test Street")
                            .addressLine2("Test Area")
                            .postcode("AB12 3CD")
                            .build())
                        .build())
                    .build()
            ))
            .build();

        when(suspenseAccountsHistoryService.getSuspenseItemHistory(any(), any())).thenReturn(itemHistory);

        //  Call the API Controller:
        ResponseEntity<SuspenseItemHistoryCommonStrict> response =
            suspenseAccountsApiController.getSuspenseItemHistory((short) 1, 1L);

        assertEquals(itemHistory, response.getBody());
        assertNotNull(response.getBody());
        assertNotNull(response.getBody().getBusinessUnitId());
        assertNotNull(response.getBody().getSuspenseItemId());
        assertNotNull(response.getBody().getSuspenseNotes());
        assertNotNull(response.getBody().getSuspenseNotes().get().getFirst().getNote());
        assertNotNull(
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getNote()).getNoteText());

        assertEquals(1, response.getBody().getBusinessUnitId());
        assertEquals(1, response.getBody().getSuspenseItemId());
        assertEquals(1, response.getBody().getSuspenseNotes().get().size());
        assertEquals(RecordTypeEnum.SUSPENSE_ITEMS, Objects.requireNonNull(
            response.getBody().getSuspenseNotes().get().getFirst().getNote()).getRecordType());
        assertEquals("Test Note", Objects.requireNonNull(
            response.getBody().getSuspenseNotes().get().getFirst().getNote()).getNoteText());
        assertEquals(NoteTypeEnum.AA, Objects.requireNonNull(
            response.getBody().getSuspenseNotes().get().getFirst().getNote()).getNoteType());
        assertEquals(1, response.getBody().getSuspenseTransactions().size());
    }

    @Test
    public void testGetSuspenseAccountItemHistoryAndTransactions_rejectsMissingItem() {
        when(suspenseAccountsHistoryService.getSuspenseItemHistory(any(), any()))
            .thenThrow(new EntityNotFoundException("Suspense item not found in the requested business unit"));

        assertThrows(EntityNotFoundException.class, () -> {
            suspenseAccountsApiController.getSuspenseItemHistory((short) 123, 12345L);
        });
    }

    @Test
    @Description("Test that when API returns valid suspense account item history and transactions")
    public void testGetValidSuspenseAccountItemHistoryAndTransactions() {
        SuspenseItemHistoryCommonStrict itemHistory = SuspenseItemHistoryCommonStrict
            .builder()
            .version(BigInteger.valueOf(1))
            .businessUnitId(1)
            .suspenseItemId(1L)
            .suspenseNotes(List.of(
                SuspenseNoteCommonStrict
                    .builder()
                    .note(NoteCommon
                        .builder()
                        .recordType(RecordTypeEnum.SUSPENSE_ITEMS)
                        .recordId("12345")
                        .noteText("Test Note")
                        .noteType(NoteTypeEnum.AA)
                        .build())
                    .postedDetails(PostedDetailsCommon
                        .builder()
                        .postedDate(LocalDateTime.of(2023, 1, 1, 0, 0))
                        .postedBy("Test User")
                        .postedByName("Test User")
                        .build())
                    .build()
            ))
            .suspenseTransactions(List.of(
                SuspenseTransactionCommonStrict
                    .builder()
                    .transactionId(1L)
                    .transactionType(TransactionTypeCommonStrict
                        .builder()
                        .transactionTypeCode(TransactionTypeCodeCommonStrict.CC)
                        .transactionTypeDisplayName("Cancelled cheque (Fines)")
                        .build())
                    .postedDetails(PostedDetailsCommon
                        .builder()
                        .postedDate(LocalDateTime.of(2026, 1, 1, 0, 0))
                        .postedBy("Test User One")
                        .postedByName("Test User One")
                        .build())
                    .build()
            ))
            .build();
        when(suspenseAccountsHistoryService.getSuspenseItemHistory(any(), any())).thenReturn(itemHistory);

        var response = suspenseAccountsApiController.getSuspenseItemHistory((short) 1, 1L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals(BigInteger.valueOf(1), response.getBody().getVersion());
        assertEquals(1, response.getBody().getBusinessUnitId());
        assertEquals(1, response.getBody().getSuspenseItemId());
        assertEquals(1L, response.getBody().getSuspenseItemId());

        assertNotNull(response.getBody().getSuspenseNotes());
        assertNotNull(response.getBody().getSuspenseTransactions());
        assertEquals(1, response.getBody().getSuspenseNotes().get().size());
        assertEquals(1, response.getBody().getSuspenseTransactions().size());

        //  Notes:
        assertNotNull(response.getBody().getSuspenseNotes().get().getFirst().getNote());
        assertEquals(RecordTypeEnum.SUSPENSE_ITEMS,
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getNote()).getRecordType());
        assertEquals("12345",
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getNote()).getRecordId());
        assertEquals("Test Note",
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getNote()).getNoteText());
        assertEquals(NoteTypeEnum.AA,
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getNote()).getNoteType());
        assertNotNull(response.getBody().getSuspenseNotes().get().getFirst().getPostedDetails());
        assertEquals(LocalDateTime.of(2023, 1, 1, 0, 0),
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getPostedDetails())
                .getPostedDate());
        assertEquals("Test User",
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getPostedDetails())
                .getPostedBy().orElse(null));
        assertEquals("Test User",
            Objects.requireNonNull(response.getBody().getSuspenseNotes().get().getFirst().getPostedDetails())
                .getPostedByName().orElse(null));

        //  Transactions:
        assertNotNull(response.getBody().getSuspenseTransactions().getFirst());
        assertEquals(1L, response.getBody().getSuspenseTransactions().getFirst().getTransactionId());

        assertNotNull(response.getBody().getSuspenseTransactions().getFirst().getTransactionType());
        assertEquals(TransactionTypeCodeCommonStrict.CC,
            Objects.requireNonNull(response.getBody().getSuspenseTransactions().getFirst().getTransactionType())
                .getTransactionTypeCode());
        assertEquals("Cancelled cheque (Fines)",
            Objects.requireNonNull(response.getBody().getSuspenseTransactions().getFirst().getTransactionType())
                .getTransactionTypeDisplayName());
        assertNotNull(response.getBody().getSuspenseTransactions().getFirst().getPostedDetails());
        assertEquals(LocalDateTime.of(2026, 1, 1, 0, 0),
            Objects.requireNonNull(response.getBody().getSuspenseTransactions().getFirst().getPostedDetails())
                .getPostedDate());
        assertEquals("Test User One",
            Objects.requireNonNull(response.getBody().getSuspenseTransactions().getFirst().getPostedDetails())
                .getPostedBy().orElse(null));
        assertEquals("Test User One",
            Objects.requireNonNull(response.getBody().getSuspenseTransactions().getFirst().getPostedDetails())
                .getPostedByName().orElse(null));
    }

}
