package uk.gov.hmcts.opal.service.opal;

import static uk.gov.hmcts.opal.authorisation.model.FinesPermission.MANAGE_SUSPENSE_ITEMS;
import static uk.gov.hmcts.opal.util.VersionUtils.extractBigInteger;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.PersistenceException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsers;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.CreditorTransactionEntity;
import uk.gov.hmcts.opal.entity.CreditorTransactionType;
import uk.gov.hmcts.opal.entity.NoteEntity;
import uk.gov.hmcts.opal.entity.NoteType;
import uk.gov.hmcts.opal.entity.PartyAccountType;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.SuspenseItemEntity;
import uk.gov.hmcts.opal.entity.SuspenseTransactionEntity;
import uk.gov.hmcts.opal.entity.SuspenseTransactionType;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.exception.InvalidReferenceValidationException;
import uk.gov.hmcts.opal.generated.model.RepaySuspenseItemPaymentDetailsSuspenseItems;
import uk.gov.hmcts.opal.generated.model.RepaySuspenseItemToThirdPartyRequestSuspenseItems;
import uk.gov.hmcts.opal.generated.model.RepaySuspenseItemToThirdPartyResponseSuspenseItems;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.CreditorTransactionRepository;
import uk.gov.hmcts.opal.repository.NoteRepository;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.gov.hmcts.opal.repository.SuspenseItemRepository;
import uk.gov.hmcts.opal.repository.SuspenseTransactionRepository;
import uk.gov.hmcts.opal.service.UserStateService;

@Service
@RequiredArgsConstructor
public class SuspenseRepaymentService {

    private final UserStateService userStateService;
    private final BusinessUnitService businessUnitService;
    private final SuspenseItemRepository suspenseItemRepository;
    private final SuspenseTransactionRepository suspenseTransactionRepository;
    private final CreditorAccountRepository creditorAccountRepository;
    private final CreditorTransactionRepository creditorTransactionRepository;
    private final PartyRepository partyRepository;
    private final NoteRepository noteRepository;
    private final MinorCreditorPdplLoggingService pdplLoggingService;
    private final EntityManager entityManager;
    private final Clock clock;

    @Transactional
    public RepaySuspenseItemToThirdPartyResponseSuspenseItems repay(
        Long itemId, Short businessUnitId, String ifMatch, RepaySuspenseItemToThirdPartyRequestSuspenseItems request) {

        UserStateV2 user = userStateService.getUserStateFromSecurityContext();
        DomainBusinessUnitUsers businessUnitUsers = user.getDomainBusinessUnitUsers(Domain.FINES);
        if (!businessUnitService.hasBusinessUnitUserWithPermission(
            businessUnitUsers, businessUnitId, MANAGE_SUSPENSE_ITEMS)) {
            throw new PermissionNotAllowedException(businessUnitId, MANAGE_SUSPENSE_ITEMS);
        }
        final String postedBy = businessUnitService.getBusinessUnitUserIdForBusinessUnit(
            businessUnitUsers, businessUnitId, MANAGE_SUSPENSE_ITEMS);

        SuspenseItemEntity item = suspenseItemRepository.findBySuspenseItemId(itemId)
            .filter(found -> businessUnitId.equals(found.getSuspenseAccount().getBusinessUnit().getBusinessUnitId()))
            .orElseThrow(() -> new EntityNotFoundException("Suspense item not found in the requested business unit"));
        if (!ifMatch.trim().matches("[0-9]+|\"[0-9]+\"")) {
            throw new InvalidReferenceValidationException("If-Match must contain a suspense item version");
        }
        if (!item.getVersion().equals(extractBigInteger(ifMatch))) {
            throw new ObjectOptimisticLockingFailureException(SuspenseItemEntity.class, itemId,
                "Some information on this page may be out of date.", null);
        }

        BigDecimal amount = request.getAmount();
        if (amount.compareTo(suspenseTransactionRepository.getBalance(itemId)) > 0) {
            throw new InvalidReferenceValidationException("Repayment amount cannot exceed the suspense item balance");
        }

        String accountNumber = creditorAccountRepository.allocateAccountNumber(businessUnitId);
        PartyEntity party = partyRepository.save(createParty(request));
        CreditorAccountEntity creditor = saveCreditorAccount(businessUnitId, party.getPartyId(), accountNumber,
            request.getPayment());
        Long creditorId = creditor.getCreditorAccountId();
        LocalDateTime postedDate = LocalDateTime.now(clock);
        String postedByName = user.getUsername();
        Long transactionId = suspenseTransactionRepository.save(SuspenseTransactionEntity.builder()
            .suspenseItem(item)
            .postedDate(postedDate)
            .postedBy(postedBy)
            .postedByName(postedByName)
            .transactionType(SuspenseTransactionType.RP)
            .amount(amount.negate())
            .associatedRecordType(AssociatedRecordType.CREDITOR_ACCOUNTS)
            .associatedRecordId(creditorId.toString())
            .build()).getSuspenseTransactionId();

        var creditorTransaction = CreditorTransactionEntity.builder()
            .creditorAccountId(creditorId)
            .postedDate(postedDate)
            .postedBy(postedBy)
            .postedByName(postedByName)
            .paymentProcessed(false);
        final Long creditId = creditorTransactionRepository.save(creditorTransaction
            .transactionType(CreditorTransactionType.REPSUS)
            .transactionAmount(amount)
            .associatedRecordType(AssociatedRecordType.SUSPENSE_TRANSACTIONS)
            .associatedRecordId(transactionId.toString())
            .build()).getCreditorTransactionId();
        final Long paymentId = creditorTransactionRepository.save(creditorTransaction
            .transactionType(creditor.isPayByBacs() ? CreditorTransactionType.BACS : CreditorTransactionType.CHEQUE)
            .transactionAmount(amount.negate())
            .associatedRecordType(null)
            .associatedRecordId(null)
            .build()).getCreditorTransactionId();

        final Long noteId = noteRepository.save(NoteEntity.builder()
            .noteType(NoteType.AA)
            .associatedRecordType(AssociatedRecordType.SUSPENSE_ITEMS)
            .associatedRecordId(itemId.toString())
            .noteText(request.getNoteText())
            .postedDate(postedDate)
            .businessUnitUserId(postedBy)
            .postedByUsername(postedByName)
            .build()).getNoteId();

        long version = item.getVersion().longValueExact();
        // The procedure compares the stored version directly. Materialise the API version for a legacy NULL.
        item.setVersionNumber(version);
        suspenseItemRepository.recordRepayment(itemId, version, amount);
        entityManager.refresh(item);

        Long controlTotalId = suspenseItemRepository.findRepaymentControlTotalId(
            businessUnitId, transactionId.toString())
            .orElseThrow(() -> new PersistenceException("Repayment control total was not created"));
        Long courtFeeReceivedId = suspenseItemRepository.findRepaymentCourtFeeReceivedId(transactionId);

        pdplLoggingService.logSuspenseRepaymentAfterCommit(creditorId, user.getUserId());

        return RepaySuspenseItemToThirdPartyResponseSuspenseItems.builder()
            .suspenseItemVersion(item.getVersion().longValueExact())
            .creditorAccountId(creditorId)
            .partyId(party.getPartyId())
            .creditorTransactions(List.of(creditId, paymentId))
            .suspenseTransactionId(transactionId)
            .noteId(noteId)
            .controlTotalId(controlTotalId)
            .courtFeeReceivedId(courtFeeReceivedId)
            .build();
    }

    private PartyEntity createParty(RepaySuspenseItemToThirdPartyRequestSuspenseItems request) {
        var details = request.getPartyDetails();
        var party = PartyEntity.builder().accountType(PartyAccountType.CREDITOR)
            .organisation(details.getOrganisationFlag());
        if (details.getOrganisationFlag()) {
            party.organisationName(details.getOrganisationDetails().getOrganisationName());
        } else {
            var individual = details.getIndividualDetails();
            party.surname(individual.getSurname()).forenames(individual.getForenames()).title(individual.getTitle());
        }
        var address = request.getAddress();
        if (address != null) {
            party.addressLine1(address.getAddressLine1())
                .addressLine2(address.getAddressLine2())
                .addressLine3(address.getAddressLine3())
                .addressLine4(address.getAddressLine4())
                .addressLine5(address.getAddressLine5())
                .postcode(address.getPostcode());
        }
        return party.build();
    }

    private CreditorAccountEntity saveCreditorAccount(Short businessUnitId, Long partyId, String accountNumber,
                                                      RepaySuspenseItemPaymentDetailsSuspenseItems payment) {
        return creditorAccountRepository.save(CreditorAccountEntity.builder()
            .businessUnitId(businessUnitId)
            .accountNumber(accountNumber)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(partyId)
            .repayment(true)
            .prosecutionService(false)
            .holdPayout(false)
            .payByBacs(payment.getPayByBacs())
            .bankAccountName(payment.getAccountName())
            .bankAccountNumber(payment.getAccountNumber())
            .bankSortCode(payment.getSortCode())
            .bankAccountReference(payment.getAccountReference())
            .versionNumber(1L)
            .build());
    }
}
