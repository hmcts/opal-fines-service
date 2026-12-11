package uk.gov.hmcts.opal.mapper.legacy;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.dto.legacy.MinorCreditorHistoryLegacyResponse;
import uk.gov.hmcts.opal.dto.legacy.MinorCreditorHistoryLegacyResponse.LegacyCreditorTransactionStatusReference;
import uk.gov.hmcts.opal.dto.legacy.MinorCreditorHistoryLegacyResponse.LegacyCreditorTransactionTypeReference;
import uk.gov.hmcts.opal.dto.legacy.MinorCreditorHistoryLegacyResponse.LegacyMinorCreditorAccountHistoryItem;
import uk.gov.hmcts.opal.dto.legacy.MinorCreditorHistoryLegacyResponse.LegacyMinorCreditorHistoryDetails;
import uk.gov.hmcts.opal.dto.legacy.MinorCreditorHistoryLegacyResponse.LegacyMinorCreditorHistoryPostedDetails;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountHistoryRequest;
import uk.gov.hmcts.opal.dto.response.GetMinorCreditorHistoryResponse;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorHistoryFilters;
import uk.gov.hmcts.opal.generated.model.AmendmentTypeCommon;
import uk.gov.hmcts.opal.generated.model.CreditorTransactionDetailsHistory;
import uk.gov.hmcts.opal.generated.model.CreditorTransactionStatusReferenceCommon;
import uk.gov.hmcts.opal.generated.model.CreditorTransactionTypeReferenceCommon;
import uk.gov.hmcts.opal.generated.model.MinorCreditorHistoryItemHistory;
import uk.gov.hmcts.opal.generated.model.NoteDetailsHistory;

class MinorCreditorHistoryLegacyMapperTest {

    private final LegacyMinorCreditorHistoryMapper mapper = new LegacyMinorCreditorHistoryMapper();

    @Test
    void toLegacyRequest_whenNoFilters_mapsAccountIdAndAllItemTypes() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(null, null, null);

        // Act
        LegacyGetMinorCreditorAccountHistoryRequest result = mapper.toLegacyRequest(101L, filters);

        // Assert
        assertEquals("101", result.getCreditorAccountId());
        assertNull(result.getFromDate());
        assertNull(result.getToDate());
        assertEquals(List.of("Amendment", "Financial", "Note"), result.getItemTypes());
    }

    @Test
    void toLegacyRequest_whenDateRangeAndSingleType_mapsFilters() {
        // Arrange
        LocalDate dateFrom = LocalDate.of(2026, 1, 10);
        LocalDate dateTo = LocalDate.of(2026, 1, 31);
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(dateFrom, dateTo, List.of("note"));

        // Act
        LegacyGetMinorCreditorAccountHistoryRequest result = mapper.toLegacyRequest(202L, filters);

        // Assert
        assertEquals("202", result.getCreditorAccountId());
        assertEquals(dateFrom, result.getFromDate());
        assertEquals(dateTo, result.getToDate());
        assertEquals(List.of("Note"), result.getItemTypes());
    }

    @Test
    void toLegacyRequest_whenAllTypesSelected_mapsAllItemTypes() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(
            null,
            null,
            List.of("note,financial,amendment")
        );

        // Act
        LegacyGetMinorCreditorAccountHistoryRequest result = mapper.toLegacyRequest(303L, filters);

        // Assert
        assertEquals(List.of("Amendment", "Financial", "Note"), result.getItemTypes());
    }

    @Test
    void toLegacyRequest_whenSomeTypes_mapsTypesInStableOrder() {
        // Arrange
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(
            null,
            null,
            List.of("note,financial")
        );

        // Act
        LegacyGetMinorCreditorAccountHistoryRequest result = mapper.toLegacyRequest(404L, filters);

        // Assert
        assertEquals(List.of("Financial", "Note"), result.getItemTypes());
    }

    @Test
    void toOpal_whenLegacyResponseAndVersionNull_returnsEmptyHistoryWithDefaultVersion() {
        // Arrange

        // Act
        GetMinorCreditorHistoryResponse result = mapper.toOpal(null, null);

        // Assert
        assertEquals(BigInteger.ONE, result.getVersion());
        assertEquals(0, result.getPayload().getHistoryItems().size());
    }

    @Test
    void toOpal_mapsItemsAndSortsNewestToOldest() {
        // Arrange
        BigInteger version = new BigInteger("123456789012345678901234567890");
        MinorCreditorHistoryLegacyResponse legacy = MinorCreditorHistoryLegacyResponse.builder()
            .historyItems(List.of(
                noteItem(LocalDateTime.of(2026, 1, 11, 9, 0), "note one"),
                amendmentItem(LocalDateTime.of(2026, 1, 12, 10, 0), "Address", "Old", "New"),
                financialItem(LocalDateTime.of(2026, 1, 13, 11, 0), "PAYMNT", "P", BigDecimal.valueOf(25.50))
            ))
            .build();

        // Act
        GetMinorCreditorHistoryResponse result = mapper.toOpal(legacy, version);

        // Assert
        assertEquals(version, result.getVersion());
        List<MinorCreditorHistoryItemHistory> historyItems = result.getPayload().getHistoryItems();
        assertEquals(3, historyItems.size());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.FINANCIAL, historyItems.get(0).getType());
        assertEquals(LocalDateTime.of(2026, 1, 13, 11, 0),
                     historyItems.get(0).getPostedDetails().getPostedDate());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.AMENDMENT, historyItems.get(1).getType());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.NOTE, historyItems.get(2).getType());
    }

    @Test
    void toOpal_preservesDuplicateItemsAndOrdersSameDayItemsDeterministically() {
        // Arrange
        LocalDateTime postedDate = LocalDateTime.of(2026, 3, 1, 10, 0);
        MinorCreditorHistoryLegacyResponse legacy = MinorCreditorHistoryLegacyResponse.builder()
            .historyItems(List.of(
                financialItem(postedDate, "PAYMNT", "C", BigDecimal.valueOf(10L), "PAY-1"),
                amendmentItem(postedDate, "Hold Pay Out", "false", "true"),
                financialItem(postedDate, "PAYMNT", "C", BigDecimal.valueOf(20L), "PAY-2"),
                amendmentItem(postedDate, "Hold Pay Out", "true", "false"),
                noteItem(postedDate, "Same-day note")
            ))
            .build();

        // Act
        GetMinorCreditorHistoryResponse result = mapper.toOpal(legacy, BigInteger.ONE);

        // Assert
        List<MinorCreditorHistoryItemHistory> historyItems = result.getPayload().getHistoryItems();
        assertEquals(5, historyItems.size());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.AMENDMENT, historyItems.get(0).getType());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.AMENDMENT, historyItems.get(1).getType());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.FINANCIAL, historyItems.get(2).getType());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.FINANCIAL, historyItems.get(3).getType());
        assertEquals(MinorCreditorHistoryItemHistory.TypeEnum.NOTE, historyItems.get(4).getType());

        AmendmentTypeCommon firstAmendment = assertInstanceOf(
            AmendmentTypeCommon.class,
            historyItems.get(0).getDetails()
        );
        AmendmentTypeCommon secondAmendment = assertInstanceOf(
            AmendmentTypeCommon.class,
            historyItems.get(1).getDetails()
        );
        assertEquals("false", firstAmendment.getOldValue());
        assertEquals("true", firstAmendment.getNewValue());
        assertEquals("true", secondAmendment.getOldValue());
        assertEquals("false", secondAmendment.getNewValue());

        CreditorTransactionDetailsHistory firstFinancial = assertInstanceOf(
            CreditorTransactionDetailsHistory.class,
            historyItems.get(2).getDetails()
        );
        CreditorTransactionDetailsHistory secondFinancial = assertInstanceOf(
            CreditorTransactionDetailsHistory.class,
            historyItems.get(3).getDetails()
        );
        assertEquals("PAY-1", firstFinancial.getPaymentReference());
        assertEquals("PAY-2", secondFinancial.getPaymentReference());

        List<MinorCreditorHistoryItemHistory> repeatedHistoryItems = mapper.toOpal(legacy, BigInteger.ONE).getPayload()
            .getHistoryItems();
        assertEquals(historyItems, repeatedHistoryItems);
    }

    @Test
    void toOpal_mapsAmendmentDetails() {
        // Arrange
        MinorCreditorHistoryLegacyResponse legacy = MinorCreditorHistoryLegacyResponse.builder()
            .historyItems(List.of(amendmentItem(LocalDateTime.of(2026, 2, 1, 10, 0),
                                                "Sort code", "123456", "654321")))
            .build();

        // Act
        GetMinorCreditorHistoryResponse result = mapper.toOpal(legacy, BigInteger.ONE);

        // Assert
        MinorCreditorHistoryItemHistory historyItem = result.getPayload().getHistoryItems().getFirst();
        AmendmentTypeCommon details = assertInstanceOf(AmendmentTypeCommon.class, historyItem.getDetails());
        assertEquals("Sort code", details.getAttributeName());
        assertEquals("123456", details.getOldValue());
        assertEquals("654321", details.getNewValue());
        assertNull(historyItem.getAmount());
    }

    @Test
    void toOpal_masksBacsAmendmentValues() {
        // Arrange
        MinorCreditorHistoryLegacyResponse legacy = MinorCreditorHistoryLegacyResponse.builder()
            .historyItems(List.of(amendmentItem(
                LocalDateTime.of(2026, 2, 1, 10, 0),
                "BACS Account Number",
                "12345678",
                "87654321"
            )))
            .build();

        // Act
        GetMinorCreditorHistoryResponse result = mapper.toOpal(legacy, BigInteger.ONE);

        // Assert
        AmendmentTypeCommon details = assertInstanceOf(
            AmendmentTypeCommon.class,
            result.getPayload().getHistoryItems().getFirst().getDetails()
        );
        assertEquals("******78", details.getOldValue());
        assertEquals("******21", details.getNewValue());
    }

    @Test
    void toOpal_mapsNoteDetails() {
        // Arrange
        MinorCreditorHistoryLegacyResponse legacy = MinorCreditorHistoryLegacyResponse.builder()
            .historyItems(List.of(noteItem(LocalDateTime.of(2026, 2, 2, 11, 0), "Minor creditor note")))
            .build();

        // Act
        GetMinorCreditorHistoryResponse result = mapper.toOpal(legacy, BigInteger.ONE);

        // Assert
        NoteDetailsHistory details = assertInstanceOf(
            NoteDetailsHistory.class,
            result.getPayload().getHistoryItems().getFirst().getDetails()
        );
        assertEquals("Minor creditor note", details.getNoteText());
    }

    @Test
    void toOpal_preservesFinancialDisplayNames() {
        // Arrange
        MinorCreditorHistoryLegacyResponse legacy = MinorCreditorHistoryLegacyResponse.builder()
            .historyItems(List.of(financialItem(
                LocalDateTime.of(2026, 2, 3, 12, 0),
                "PAYMNT",
                "P",
                BigDecimal.valueOf(15.25)
            )))
            .build();

        // Act
        GetMinorCreditorHistoryResponse result = mapper.toOpal(legacy, BigInteger.ONE);

        // Assert
        MinorCreditorHistoryItemHistory historyItem = result.getPayload().getHistoryItems().getFirst();
        CreditorTransactionDetailsHistory details = assertInstanceOf(
            CreditorTransactionDetailsHistory.class,
            historyItem.getDetails()
        );
        assertEquals(BigDecimal.valueOf(15.25), historyItem.getAmount());
        assertEquals(
            CreditorTransactionTypeReferenceCommon.TransactionTypeEnum.PAYMNT,
            details.getTransactionType().getTransactionType()
        );
        assertEquals("Payment", details.getTransactionType().getTransactionTypeDisplayName());
        assertEquals(
            CreditorTransactionStatusReferenceCommon.CreditorTransactionStatusEnum.P,
            details.getStatus().getCreditorTransactionStatus()
        );
        assertEquals("Pending", details.getStatus().getCreditorTransactionStatusDisplayName());
        assertEquals(LocalDateTime.of(2026, 2, 3, 0, 0), details.getStatusDate());
        assertEquals("Minor creditor", details.getAssociatedRecordType());
        assertEquals("777", details.getAssociatedRecordId());
        assertEquals("MC-1", details.getAccountNumber());
        assertEquals("DA-1", details.getDefendantAccountNumber());
        assertEquals(909L, details.getDefendantAccountId());
    }

    @Test
    void toOpal_whenItemTypesAreNull_mapsToAllSupportedItemTypes() {
        MinorCreditorHistoryFilters filters = MinorCreditorHistoryFilters.from(null, null, null);

        LegacyGetMinorCreditorAccountHistoryRequest result = mapper.toLegacyRequest(404L, filters);

        assertEquals(List.of("Amendment", "Financial", "Note"), result.getItemTypes());
    }

    @Test
    void toOpal_whenAllItemTypesProvided_mapsToAllSupportedItemTypes() {
        MinorCreditorHistoryFilters filters =
            MinorCreditorHistoryFilters.from(null, null, List.of("note,financial,amendment"));

        LegacyGetMinorCreditorAccountHistoryRequest result = mapper.toLegacyRequest(404L, filters);

        assertEquals(List.of("Amendment", "Financial", "Note"), result.getItemTypes());
    }

    @Test
    void toOpal_whenSelectedItemTypesProvided_mapsOnlySelectedItemTypes() {
        MinorCreditorHistoryFilters filters =
            MinorCreditorHistoryFilters.from(null, null, List.of("amendment"));

        LegacyGetMinorCreditorAccountHistoryRequest result = mapper.toLegacyRequest(404L, filters);

        assertEquals(List.of("Amendment"), result.getItemTypes());
    }

    @Test
    void toOpal_prefersNestedFinancialDetails() {
        LegacyMinorCreditorAccountHistoryItem item =
            financialItem(LocalDateTime.of(2026, 2, 3, 12, 0), "PAYMNT", "P", BigDecimal.valueOf(15.25));
        LegacyMinorCreditorHistoryDetails nestedDetails = item.getDetails();

        item.setDetails(LegacyMinorCreditorHistoryDetails.builder()
            .paymentReference("REFERENCE")
            .creditorTransactionDetails(nestedDetails)
            .build());

        MinorCreditorHistoryLegacyResponse legacyResponse = MinorCreditorHistoryLegacyResponse.builder()
                .historyItems(List.of(item)).build();

        GetMinorCreditorHistoryResponse response = mapper.toOpal(legacyResponse, BigInteger.ONE);

        CreditorTransactionDetailsHistory details = assertInstanceOf(
            CreditorTransactionDetailsHistory.class, response.getPayload().getHistoryItems().getFirst().getDetails());
        assertEquals("PAY-1", details.getPaymentReference());
        assertEquals(CreditorTransactionTypeReferenceCommon.TransactionTypeEnum.PAYMNT,
            details.getTransactionType().getTransactionType());
        assertEquals(LocalDateTime.of(2026, 2, 3, 0, 0), details.getStatusDate());
    }

    private LegacyMinorCreditorAccountHistoryItem amendmentItem(
        LocalDateTime postedDate,
        String attributeName,
        String oldValue,
        String newValue) {

        return LegacyMinorCreditorAccountHistoryItem.builder()
            .postedDetails(postedDetails(postedDate))
            .type("Amendment")
            .details(LegacyMinorCreditorHistoryDetails.builder()
                .attributeName(attributeName)
                .oldValue(oldValue)
                .newValue(newValue)
                .build())
            .amount(BigDecimal.TEN)
            .build();
    }

    private LegacyMinorCreditorAccountHistoryItem noteItem(LocalDateTime postedDate, String noteText) {
        return LegacyMinorCreditorAccountHistoryItem.builder()
            .postedDetails(postedDetails(postedDate))
            .type("Note")
            .details(LegacyMinorCreditorHistoryDetails.builder()
                .noteText(noteText)
                .build())
            .build();
    }

    private LegacyMinorCreditorAccountHistoryItem financialItem(
        LocalDateTime postedDate,
        String transactionType,
        String status,
        BigDecimal amount) {

        return financialItem(postedDate, transactionType, status, amount, "PAY-1");
    }

    private LegacyMinorCreditorAccountHistoryItem financialItem(
        LocalDateTime postedDate,
        String transactionType,
        String status,
        BigDecimal amount,
        String paymentReference) {

        return LegacyMinorCreditorAccountHistoryItem.builder()
            .postedDetails(postedDetails(postedDate))
            .type("Financial")
            .details(LegacyMinorCreditorHistoryDetails.builder()
                .transactionType(LegacyCreditorTransactionTypeReference.builder()
                    .transactionType(transactionType)
                    .transactionTypeDisplayName("Payment")
                    .build())
                .paymentReference(paymentReference)
                .status(LegacyCreditorTransactionStatusReference.builder()
                    .creditorTransactionStatus(status)
                    .creditorTransactionStatusDisplayName("Pending")
                    .build())
                .statusDate(LocalDate.of(2026, 2, 3))
                .associatedRecordType("Minor creditor")
                .associatedRecordId("777")
                .accountNumber("MC-1")
                .defendantAccountNumber("DA-1")
                .defendantAccountId(909L)
                .build())
            .amount(amount)
            .build();
    }

    private LegacyMinorCreditorHistoryPostedDetails postedDetails(LocalDateTime postedDate) {
        return LegacyMinorCreditorHistoryPostedDetails.builder()
            .postedDate(postedDate)
            .postedBy("user1")
            .postedByName("User One")
            .build();
    }
}
