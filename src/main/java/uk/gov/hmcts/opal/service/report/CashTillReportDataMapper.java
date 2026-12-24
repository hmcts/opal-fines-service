package uk.gov.hmcts.opal.service.report;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DestinationType;
import uk.gov.hmcts.opal.entity.PaymentInEntity;
import uk.gov.hmcts.opal.entity.SuspenseItemEntity;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.repository.DefendantAccountRepository;
import uk.gov.hmcts.opal.repository.MiscellaneousAccountRepository;
import uk.gov.hmcts.opal.repository.SuspenseItemRepository;

@Component
@RequiredArgsConstructor
public class CashTillReportDataMapper {

    private final DefendantAccountRepository defendantAccountRepository;
    private final MiscellaneousAccountRepository miscellaneousAccountRepository;
    private final SuspenseItemRepository suspenseItemRepository;

    public CashTillReportData map(boolean allocatedReport, TillEntity till, List<PaymentInEntity> payments) {
        Map<Long, String> defendantAccountNumbers = loadDefendantAccountNumbers(payments);
        Map<Long, String> miscellaneousAccountNumbers = loadMiscellaneousAccountNumbers(payments);
        Map<Long, Long> courtFeeSuspenseItemNumbers =
            allocatedReport ? loadCourtFeeSuspenseItemNumbers(payments) : Map.of();
        List<CashTillReportRow> rows = payments.stream()
            .map(payment -> toReportRow(payment, defendantAccountNumbers, miscellaneousAccountNumbers,
                allocatedReport, courtFeeSuspenseItemNumbers))
            .toList();

        return CashTillReportData.builder()
            .allocatedReport(allocatedReport)
            .businessUnit(getBusinessUnitName(till))
            .cashTillNumber(String.valueOf(till.getTillNumber()))
            .cashier(till.getOwnedBy())
            .source(till.getSource())
            .totalAmount(rows.stream().map(CashTillReportRow::getAmount).reduce(BigDecimal.ZERO, BigDecimal::add))
            .rows(rows)
            .reportMetaData(new ReportMetaData(pdpoParticipants(payments)))
            .build();
    }

    private static CashTillReportRow toReportRow(PaymentInEntity payment,
                                                 Map<Long, String> defendantAccountNumbers,
                                                 Map<Long, String> miscellaneousAccountNumbers,
                                                 boolean allocatedReport,
                                                 Map<Long, Long> courtFeeSuspenseItemNumbers) {
        boolean allocatedCourtFee = allocatedReport && isAllocatedCourtFeeWithSuspenseLink(payment);
        return CashTillReportRow.builder()
            .paymentDateTime(payment.getPaymentDate())
            .destinationType(allocatedCourtFee ? CashTillDestinationType.SA
                : CashTillDestinationType.fromPaymentDestinationType(payment.getDestinationType()))
            .details(allocatedCourtFee
                ? resolveCourtFeeDetails(payment, courtFeeSuspenseItemNumbers)
                : resolveDetails(payment, defendantAccountNumbers, miscellaneousAccountNumbers))
            .autoPayment(payment.isAutoPayment())
            .paymentMethod(payment.getPaymentMethod() == null
                ? null
                : CashTillPaymentMethod.fromValue(payment.getPaymentMethod().name()))
            .amount(payment.getPaymentAmount())
            .receipt(payment.isReceipt())
            .balance(payment.getPaymentAmount())
            .allocated(payment.isAllocated())
            .build();
    }

    private static String getBusinessUnitName(TillEntity till) {
        BusinessUnitEntity businessUnit = till.getBusinessUnit();
        if (businessUnit == null
            || businessUnit.getBusinessUnitName() == null
            || businessUnit.getBusinessUnitName().isBlank()) {
            throw new IllegalArgumentException("Cash Till report till is missing a business unit name");
        }
        return businessUnit.getBusinessUnitName();
    }

    private static String resolveDetails(PaymentInEntity payment,
                                         Map<Long, String> defendantAccountNumbers,
                                         Map<Long, String> miscellaneousAccountNumbers) {
        if (isUnlinkedSuspensePayment(payment)) {
            return suspenseDetails(payment);
        }

        long associatedRecordId = parseAssociatedRecordId(payment);
        if (payment.getDestinationType() == DestinationType.S
            && payment.getAssociatedRecordType() == AssociatedRecordType.SUSPENSE_ITEMS) {
            return suspenseDetails(payment);
        }

        return switch (associatedRecordType(payment)) {
            case DEFENDANT_ACCOUNTS -> requireAccountNumber(
                defendantAccountNumbers.get(associatedRecordId),
                payment,
                "defendant account");
            case MISCELLANEOUS_ACCOUNTS -> requireAccountNumber(
                miscellaneousAccountNumbers.get(associatedRecordId),
                payment,
                "miscellaneous account");
            default -> throw new IllegalArgumentException(
                "Cash Till payment " + payment.getPaymentInId()
                    + " has unsupported associated_record_type " + payment.getAssociatedRecordType());
        };
    }

    private static long parseAssociatedRecordId(PaymentInEntity payment) {
        String associatedRecordId = payment.getAssociatedRecordId();
        if (associatedRecordId == null || associatedRecordId.isBlank()) {
            throw new IllegalArgumentException("Cash Till payment " + payment.getPaymentInId()
                + " is missing associated_record_id");
        }
        try {
            return Long.parseLong(associatedRecordId);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Cash Till payment " + payment.getPaymentInId()
                + " has invalid associated_record_id " + associatedRecordId, e);
        }
    }

    private static AssociatedRecordType associatedRecordType(PaymentInEntity payment) {
        AssociatedRecordType associatedRecordType = payment.getAssociatedRecordType();
        if (associatedRecordType == null) {
            throw new IllegalArgumentException("Cash Till payment " + payment.getPaymentInId()
                + " is missing associated_record_type");
        }
        return associatedRecordType;
    }

    private static String requireAccountNumber(String accountNumber, PaymentInEntity payment, String recordType) {
        if (accountNumber == null || accountNumber.isBlank()) {
            throw new EntityNotFoundException("Cash Till payment " + payment.getPaymentInId()
                + " references a missing " + recordType);
        }
        return accountNumber;
    }

    private static String resolveCourtFeeDetails(PaymentInEntity payment, Map<Long, Long> suspenseItemNumbers) {
        Long suspenseItemNumber = suspenseItemNumbers.get(parseAssociatedRecordId(payment));
        if (suspenseItemNumber == null) {
            throw new EntityNotFoundException("Cash Till payment " + payment.getPaymentInId()
                + " references a missing suspense item");
        }
        return suspenseItemNumber.toString();
    }

    private Map<Long, String> loadDefendantAccountNumbers(List<PaymentInEntity> payments) {
        List<Long> defendantAccountIds = payments.stream()
            .filter(payment -> payment.getAssociatedRecordType() == AssociatedRecordType.DEFENDANT_ACCOUNTS)
            .map(CashTillReportDataMapper::parseAssociatedRecordId)
            .distinct()
            .toList();
        if (defendantAccountIds.isEmpty()) {
            return Map.of();
        }
        return defendantAccountRepository.findAllByDefendantAccountIdIn(defendantAccountIds).stream()
            .filter(account -> account.getDefendantAccountId() != null)
            .collect(LinkedHashMap::new,
                (map, account) -> map.put(account.getDefendantAccountId(), account.getAccountNumber()),
                LinkedHashMap::putAll);
    }

    private Map<Long, String> loadMiscellaneousAccountNumbers(List<PaymentInEntity> payments) {
        List<Long> miscellaneousAccountIds = payments.stream()
            .filter(payment -> payment.getAssociatedRecordType() == AssociatedRecordType.MISCELLANEOUS_ACCOUNTS)
            .map(CashTillReportDataMapper::parseAssociatedRecordId)
            .distinct()
            .toList();
        if (miscellaneousAccountIds.isEmpty()) {
            return Map.of();
        }
        return miscellaneousAccountRepository.findAllByMiscellaneousAccountIdIn(miscellaneousAccountIds).stream()
            .filter(account -> account.getMiscellaneousAccountId() != null)
            .collect(LinkedHashMap::new,
                (map, account) -> map.put(account.getMiscellaneousAccountId(), account.getAccountNumber()),
                LinkedHashMap::putAll);
    }

    private Map<Long, Long> loadCourtFeeSuspenseItemNumbers(List<PaymentInEntity> payments) {
        List<Long> suspenseItemIds = payments.stream()
            .filter(CashTillReportDataMapper::isAllocatedCourtFeeWithSuspenseLink)
            .map(CashTillReportDataMapper::parseAssociatedRecordId)
            .distinct()
            .toList();
        if (suspenseItemIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> suspenseItemNumbers = new LinkedHashMap<>();
        for (SuspenseItemEntity item : suspenseItemRepository.findAllById(suspenseItemIds)) {
            suspenseItemNumbers.put(item.getSuspenseItemId(), item.getSuspenseItemNumber());
        }
        return suspenseItemNumbers;
    }

    private static boolean isAllocatedCourtFeeWithSuspenseLink(PaymentInEntity payment) {
        return payment.getDestinationType() == DestinationType.C && payment.isAllocated()
            && payment.getAssociatedRecordType() == AssociatedRecordType.SUSPENSE_ITEMS;
    }

    private static List<ParticipantIdentifier> pdpoParticipants(List<PaymentInEntity> payments) {
        return payments.stream()
            .filter(payment -> payment.getAssociatedRecordType() == AssociatedRecordType.DEFENDANT_ACCOUNTS)
            .map(CashTillReportDataMapper::parseAssociatedRecordId)
            .distinct()
            .map(defendantAccountId -> new ParticipantIdentifier(
                String.valueOf(defendantAccountId),
                PdplIdentifierType.DEFENDANT_ACCOUNT))
            .toList();
    }

    private static boolean isUnlinkedSuspensePayment(PaymentInEntity payment) {
        return payment.getDestinationType() == DestinationType.S
            && payment.getAssociatedRecordType() == null
            && (payment.getAssociatedRecordId() == null || payment.getAssociatedRecordId().isBlank());
    }

    private static String suspenseDetails(PaymentInEntity payment) {
        String additionalInformation = PaymentReportAdditionalInformation.displayText(payment);
        return additionalInformation == null || additionalInformation.isBlank() ? "Suspense" : additionalInformation;
    }
}
