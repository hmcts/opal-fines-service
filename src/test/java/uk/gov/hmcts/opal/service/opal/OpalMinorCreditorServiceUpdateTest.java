package uk.gov.hmcts.opal.service.opal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.LockModeType;
import jakarta.persistence.OptimisticLockException;
import java.math.BigInteger;
import java.util.Optional;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.generated.model.AddressDetailsCommon;
import uk.gov.hmcts.opal.generated.model.CreditorAccountPaymentDetailsCommon;
import uk.gov.hmcts.opal.generated.model.IndividualDetailsCommon;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountResponseMinorCreditorPayment;
import uk.gov.hmcts.opal.generated.model.PatchMinorCreditorAccountRequest;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PayByBacsCommon;
import uk.gov.hmcts.opal.generated.model.PaymentHoldCommon;
import uk.gov.hmcts.opal.mapper.MinorCreditorAccountUpdateMapper;
import uk.gov.hmcts.opal.mapper.MinorCreditorAccountResponseMapper;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.MinorCreditorAccountHeaderRepository;
import uk.gov.hmcts.opal.repository.MinorCreditorRepository;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.gov.hmcts.opal.service.UserStateService;

@ExtendWith(MockitoExtension.class)
class OpalMinorCreditorServiceUpdateTest {

    @Mock
    private CreditorAccountRepository creditorAccountRepository;

    @Mock
    private PartyRepository partyRepository;

    @Mock
    private MinorCreditorRepository minorCreditorRepository;

    @Mock
    private MinorCreditorAccountHeaderRepository minorCreditorAccountHeaderRepository;

    @Mock
    private AmendmentService amendmentService;

    @Mock
    private MinorCreditorAccountUpdateMapper minorCreditorAccountUpdateMapper;

    @Mock
    private MinorCreditorAccountResponseMapper minorCreditorAccountResponseMapper;

    @Mock
    private EntityManager entityManager;

    @Mock
    private MinorCreditorPdplLoggingService pdplLoggingService;

    @Mock
    private UserStateService userStateService;

    @InjectMocks
    private OpalMinorCreditorService service;

    @AfterEach
    void noUnexpectedPdplLogging() {
        verifyNoMoreInteractions(pdplLoggingService, userStateService);
    }

    @Test
    void updateMinorCreditorAccount_success_updatesAccountAndReturnsResponse() {
        // Arrange
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate();

        // Act
        MinorCreditorAccountResponse response = performUpdate(scenario);

        // Assert
        assertSame(scenario.mappedResponse(), response);
        assertEquals(BigInteger.valueOf(5L), response.getVersion());

        ArgumentCaptor<CreditorAccountEntity> entityCaptor = ArgumentCaptor.forClass(CreditorAccountEntity.class);
        verify(creditorAccountRepository).save(entityCaptor.capture());
        verify(entityManager).lock(scenario.account(), LockModeType.OPTIMISTIC_FORCE_INCREMENT);
        verify(entityManager).flush();
        CreditorAccountEntity savedAccount = entityCaptor.getValue();
        assertEquals(scenario.accountId(), savedAccount.getCreditorAccountId());
        assertEquals(CreditorAccountType.MN, savedAccount.getCreditorAccountType());
        assertEquals(scenario.businessUnitId(), savedAccount.getBusinessUnitId());
        assertEquals(201L, savedAccount.getMinorCreditorPartyId());
        assertTrue(savedAccount.isHoldPayout());
        assertEquals("NEW ACCOUNT", savedAccount.getBankAccountName());
        assertEquals("654321", savedAccount.getBankSortCode());
        assertEquals("87654321", savedAccount.getBankAccountNumber());
        assertEquals("NEW-REF", savedAccount.getBankAccountReference());
        assertFalse(savedAccount.isPayByBacs());

        verifySuccessfulPdplLogging(scenario);
    }

    @Test
    void updateMinorCreditorAccount_success_updatesPartyFromRequest() {
        // Arrange
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate();

        // Act
        performUpdate(scenario);

        // Assert
        ArgumentCaptor<PartyEntity> partyCaptor = ArgumentCaptor.forClass(PartyEntity.class);
        verify(partyRepository).save(partyCaptor.capture());
        PartyEntity savedParty = partyCaptor.getValue();
        assertEquals("Dr", savedParty.getTitle());
        assertEquals("Jane", savedParty.getForenames());
        assertEquals("Updated", savedParty.getSurname());
        assertEquals("100 New Road", savedParty.getAddressLine1());
        assertEquals("Town", savedParty.getAddressLine2());
        assertEquals("ZZ1 1ZZ", savedParty.getPostcode());

        verifySuccessfulPdplLogging(scenario);
    }

    @Test
    void updateMinorCreditorAccount_addressOnly_preservesPartyDetails() {
        // Arrange
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate(request -> request.setPartyDetails(null));

        // Act
        performUpdate(scenario);

        // Assert
        assertEquals("Smith", scenario.party().getSurname());
        assertEquals("John", scenario.party().getForenames());
        assertEquals("Mr", scenario.party().getTitle());
        assertEquals("100 New Road", scenario.party().getAddressLine1());
        verify(minorCreditorAccountUpdateMapper, never()).updatePartyDetails(any(), any());
        verify(minorCreditorAccountUpdateMapper).updateAddress(any(), eq(scenario.party()));
        verifySuccessfulPdplLogging(scenario);
    }

    @Test
    void updateMinorCreditorAccount_partyDetailsOnly_preservesAddress() {
        // Arrange
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate(request -> {
            request.setAddress(null);
            request.setPayment(null);
        });

        // Act
        performUpdate(scenario);

        // Assert
        assertEquals("Dr", scenario.party().getTitle());
        assertEquals("Jane", scenario.party().getForenames());
        assertEquals("Updated", scenario.party().getSurname());
        assertEquals("1 Any Street", scenario.party().getAddressLine1());
        assertEquals("AB1 2CD", scenario.party().getPostcode());
        verify(minorCreditorAccountUpdateMapper).updatePartyDetails(any(), eq(scenario.party()));
        verify(minorCreditorAccountUpdateMapper, never()).updateAddress(any(), any());
        verifySuccessfulPdplLogging(scenario);
    }

    @Test
    void updateMinorCreditorAccount_success_finalisesAuditBeforeResponseAndPdplLogging() {
        // Arrange
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate();

        // Act
        MinorCreditorAccountResponse response = performUpdate(scenario);

        // Assert
        assertNotNull(response);
        InOrder order = inOrder(entityManager, amendmentService, minorCreditorAccountResponseMapper,
            userStateService, pdplLoggingService);
        order.verify(entityManager).flush();
        order.verify(amendmentService).auditFinaliseStoredProc(scenario.accountId(),
            AssociatedRecordType.CREDITOR_ACCOUNTS, scenario.businessUnitId(), scenario.postedBy(),
            "Tester Name", null, "ACCOUNT_ENQUIRY");
        order.verify(minorCreditorAccountResponseMapper)
            .toMinorCreditorAccountResponse(scenario.account(), scenario.party());
        order.verify(userStateService).getUserStateV1FromSecurityContext();
        order.verify(pdplLoggingService).logUpdate(scenario.accountId(), scenario.userState());
        verify(amendmentService).auditInitialiseStoredProc(scenario.accountId(),
            AssociatedRecordType.CREDITOR_ACCOUNTS);
    }

    @Test
    void updateMinorCreditorAccount_staleEtag_throwsOptimisticLockFailureBeforeLoadingPartyOrAuditing() {
        // Arrange
        Long accountId = 101L;
        Short businessUnitId = 77;
        CreditorAccountEntity account = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .businessUnitId(businessUnitId)
            .versionNumber(5L)
            .build();
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("201").organisationFlag(false))
            .address(new AddressDetailsCommon());
        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(account));

        // Act + Assert
        assertThrows(ObjectOptimisticLockingFailureException.class, () -> service.updateMinorCreditorAccount(
            accountId, request, BigInteger.valueOf(4L), "test.user@hmcts.net", "Tester Name", businessUnitId));

        verifyNoInteractions(partyRepository, amendmentService, minorCreditorAccountUpdateMapper,
            minorCreditorAccountResponseMapper, entityManager);
    }

    @Test
    void updateMinorCreditorAccount_paymentOmitted_preservesExistingBankDetails() {
        // Arrange
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate();
        scenario.request().setPayment(null);
        scenario.request().setPayByBacs(null);

        // Act
        performUpdate(scenario);

        // Assert
        ArgumentCaptor<CreditorAccountEntity> entityCaptor = ArgumentCaptor.forClass(CreditorAccountEntity.class);
        verify(creditorAccountRepository).save(entityCaptor.capture());
        CreditorAccountEntity savedAccount = entityCaptor.getValue();
        assertEquals("A NAME", savedAccount.getBankAccountName());
        assertEquals("112233", savedAccount.getBankSortCode());
        assertEquals("12345678", savedAccount.getBankAccountNumber());
        assertEquals("REF", savedAccount.getBankAccountReference());
        assertTrue(savedAccount.isPayByBacs());
        assertTrue(savedAccount.isHoldPayout());
        verifySuccessfulPdplLogging(scenario);
    }

    @Test
    void updateMinorCreditorAccount_payByBacsOnly_updatesFlagAndPreservesBankDetails() {
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate(request -> {
            request.setPayment(null);
            request.setPayByBacs(new PayByBacsCommon().payByBacs(false));
        });

        performUpdate(scenario);

        ArgumentCaptor<CreditorAccountEntity> entityCaptor = ArgumentCaptor.forClass(CreditorAccountEntity.class);
        verify(creditorAccountRepository).save(entityCaptor.capture());
        CreditorAccountEntity savedAccount = entityCaptor.getValue();
        assertEquals("A NAME", savedAccount.getBankAccountName());
        assertEquals("112233", savedAccount.getBankSortCode());
        assertEquals("12345678", savedAccount.getBankAccountNumber());
        assertEquals("REF", savedAccount.getBankAccountReference());
        assertFalse(savedAccount.isPayByBacs());
        verifySuccessfulPdplLogging(scenario);
    }

    @Test
    void updateMinorCreditorAccount_paymentHoldOmitted_preservesExistingHold() {
        // Arrange
        SuccessfulUpdate scenario = arrangeSuccessfulUpdate();
        scenario.request().setPaymentHold(null);

        // Act
        performUpdate(scenario);

        // Assert
        ArgumentCaptor<CreditorAccountEntity> entityCaptor = ArgumentCaptor.forClass(CreditorAccountEntity.class);
        verify(creditorAccountRepository).save(entityCaptor.capture());
        CreditorAccountEntity savedAccount = entityCaptor.getValue();
        assertFalse(savedAccount.isHoldPayout());
        assertEquals("NEW ACCOUNT", savedAccount.getBankAccountName());
        assertFalse(savedAccount.isPayByBacs());
        verifySuccessfulPdplLogging(scenario);
    }

    private SuccessfulUpdate arrangeSuccessfulUpdate() {
        return arrangeSuccessfulUpdate(request -> { });
    }

    private SuccessfulUpdate arrangeSuccessfulUpdate(Consumer<PatchMinorCreditorAccountRequest> requestSetup) {
        final Long accountId = 101L;
        final BigInteger etag = BigInteger.valueOf(5L);
        final String postedBy = "test.user@hmcts.net";
        final Short businessUnitId = 77;
        final CreditorAccountEntity account = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .businessUnitId(businessUnitId)
            .minorCreditorPartyId(201L)
            .versionNumber(5L)
            .holdPayout(false)
            .payByBacs(true)
            .bankAccountName("A NAME")
            .bankSortCode("112233")
            .bankAccountNumber("12345678")
            .bankAccountReference("REF")
            .build();
        final PartyEntity party = PartyEntity.builder()
            .partyId(201L)
            .organisation(false)
            .surname("Smith")
            .forenames("John")
            .title("Mr")
            .addressLine1("1 Any Street")
            .postcode("AB1 2CD")
            .build();
        final PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon()
                              .partyId("201")
                              .organisationFlag(false)
                              .individualDetails(new IndividualDetailsCommon()
                                                     .title("Dr")
                                                     .forenames("Jane")
                                                     .surname("Updated")
                                                     .dateOfBirth("2000-02-01")
                                                     .age("24")
                                                     .nationalInsuranceNumber("QQ123456C")))
            .address(new AddressDetailsCommon()
                         .addressLine1("100 New Road")
                         .addressLine2("Town")
                         .postcode("ZZ1 1ZZ"))
            .payment(new CreditorAccountPaymentDetailsCommon()
                         .accountName("NEW ACCOUNT")
                         .sortCode("654321")
                         .accountNumber("87654321")
                         .accountReference("NEW-REF"))
            .payByBacs(new PayByBacsCommon().payByBacs(false))
            .paymentHold(new PaymentHoldCommon().holdPayment(true));
        requestSetup.accept(request);
        MinorCreditorAccountResponse mappedResponse = new MinorCreditorAccountResponse();
        mappedResponse.setCreditorAccountId(accountId);
        mappedResponse.setPayment(new MinorCreditorAccountResponseMinorCreditorPayment().holdPayment(true));
        UserState userState = UserState.builder().userId(42L).build();

        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(account));
        when(partyRepository.findById(201L)).thenReturn(Optional.of(party));
        when(minorCreditorAccountResponseMapper.toMinorCreditorAccountResponse(account, party))
            .thenReturn(mappedResponse);
        when(userStateService.getUserStateV1FromSecurityContext()).thenReturn(userState);

        MinorCreditorAccountUpdateMapper realUpdateMapper = Mappers.getMapper(MinorCreditorAccountUpdateMapper.class);
        if (request.getPartyDetails() != null) {
            doAnswer(invocation -> {
                realUpdateMapper.updatePartyDetails(invocation.getArgument(0), invocation.getArgument(1));
                return null;
            }).when(minorCreditorAccountUpdateMapper).updatePartyDetails(any(), any());
        }
        if (request.getAddress() != null) {
            doAnswer(invocation -> {
                realUpdateMapper.updateAddress(invocation.getArgument(0), invocation.getArgument(1));
                return null;
            }).when(minorCreditorAccountUpdateMapper).updateAddress(any(), any());
        }

        return new SuccessfulUpdate(accountId, etag, postedBy, businessUnitId, account, party, request,
            mappedResponse, userState);
    }

    private MinorCreditorAccountResponse performUpdate(SuccessfulUpdate scenario) {
        return service.updateMinorCreditorAccount(scenario.accountId(), scenario.request(), scenario.etag(),
            scenario.postedBy(), "Tester Name", scenario.businessUnitId());
    }

    private void verifySuccessfulPdplLogging(SuccessfulUpdate scenario) {
        verify(userStateService).getUserStateV1FromSecurityContext();
        verify(pdplLoggingService).logUpdate(scenario.accountId(), scenario.userState());
    }

    private record SuccessfulUpdate(
        Long accountId,
        BigInteger etag,
        String postedBy,
        Short businessUnitId,
        CreditorAccountEntity account,
        PartyEntity party,
        PatchMinorCreditorAccountRequest request,
        MinorCreditorAccountResponse mappedResponse,
        UserState userState
    ) { }

    @Test
    void updateMinorCreditorAccount_whenFlushDetectsConcurrentUpdate_doesNotLogSuccess() {
        CreditorAccountEntity account = CreditorAccountEntity.builder()
            .creditorAccountId(101L)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(201L)
            .versionNumber(1L)
            .build();
        PartyEntity party = PartyEntity.builder().partyId(201L).organisation(false).build();
        final PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("201").organisationFlag(false))
            .address(new AddressDetailsCommon())
            .payByBacs(new PayByBacsCommon().payByBacs(false));
        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(101L, (short) 77))
            .thenReturn(Optional.of(account));
        when(partyRepository.findById(201L)).thenReturn(Optional.of(party));
        doThrow(new OptimisticLockException("Concurrent update")).when(entityManager).flush();

        assertThrows(OptimisticLockException.class, () -> service.updateMinorCreditorAccount(
            101L, request, BigInteger.ONE, "test.user", "Test User", (short) 77));
    }

    @Test
    void updateMinorCreditorAccount_missingCreditorAccount_throwsEntityNotFoundException() {
        // Arrange
        Long accountId = 999L;
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("1").organisationFlag(false))
            .address(new AddressDetailsCommon());

        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, (short) 77))
            .thenReturn(Optional.empty());

        // Act + Assert
        assertThrows(
            EntityNotFoundException.class,
            () -> service.updateMinorCreditorAccount(accountId, request, BigInteger.ONE, "test.user", "Test User",
                (short) 77)
        );
    }

    @ParameterizedTest(name = "creditor account type {0} is rejected")
    @NullSource
    @EnumSource(value = CreditorAccountType.class, names = "MJ")
    void updateMinorCreditorAccount_nullOrNonMinorType_throwsEntityNotFoundException(
        CreditorAccountType accountType) {
        // Arrange
        Long accountId = 102L;
        Short businessUnitId = 77;
        CreditorAccountEntity account = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(accountType)
            .businessUnitId(businessUnitId)
            .versionNumber(1L)
            .build();
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("1").organisationFlag(false))
            .address(new AddressDetailsCommon());
        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(account));

        // Act + Assert
        assertThrows(EntityNotFoundException.class, () -> service.updateMinorCreditorAccount(
            accountId, request, BigInteger.ONE, "test.user", "Test User", businessUnitId));
    }

    @Test
    void updateMinorCreditorAccount_nullVersion_throwsResourceConflictException() {
        Long accountId = 107L;
        Short businessUnitId = 77;
        CreditorAccountEntity account = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .businessUnitId(businessUnitId)
            .minorCreditorPartyId(201L)
            .versionNumber(null)
            .build();

        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("201").organisationFlag(false))
            .address(new AddressDetailsCommon());

        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(account));

        assertThrows(
            ResourceConflictException.class,
            () -> service.updateMinorCreditorAccount(accountId, request, BigInteger.ONE, "test.user", "Test User",
                businessUnitId)
        );
    }

    @Test
    void updateMinorCreditorAccount_missingParty_throwsEntityNotFoundException() {
        // Arrange
        Long accountId = 103L;
        Short businessUnitId = 55;
        CreditorAccountEntity minorAccount = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(999L)
            .businessUnitId(businessUnitId)
            .versionNumber(3L)
            .build();

        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("999").organisationFlag(false))
            .address(new AddressDetailsCommon());

        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(minorAccount));
        when(partyRepository.findById(999L)).thenReturn(Optional.empty());
        BigInteger currentVersion = BigInteger.valueOf(3L);

        // Act + Assert
        assertThrows(
            EntityNotFoundException.class,
            () -> service.updateMinorCreditorAccount(accountId, request, currentVersion, "test.user", "Test User",
                businessUnitId)
        );
    }

    @Test
    void updateMinorCreditorAccount_partyIdMismatch_throwsIllegalArgumentException() {
        Long accountId = 104L;
        Short businessUnitId = 55;
        CreditorAccountEntity minorAccount = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(201L)
            .businessUnitId(businessUnitId)
            .versionNumber(3L)
            .build();

        PartyEntity party = PartyEntity.builder().partyId(201L).organisation(false).build();
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("202").organisationFlag(false))
            .address(new AddressDetailsCommon());

        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(minorAccount));
        when(partyRepository.findById(201L)).thenReturn(Optional.of(party));
        BigInteger currentVersion = BigInteger.valueOf(3L);

        assertThrows(
            IllegalArgumentException.class,
            () -> service.updateMinorCreditorAccount(accountId, request, currentVersion, "test.user", "Test User",
                businessUnitId)
        );
    }

    @ParameterizedTest(name = "party id '{0}' is rejected as missing")
    @NullSource
    @ValueSource(strings = " ")
    void updateMinorCreditorAccount_missingOrBlankPartyId_throwsIllegalArgumentException(String partyId) {
        // Arrange
        Long accountId = 105L;
        Short businessUnitId = 55;
        CreditorAccountEntity minorAccount = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(201L)
            .businessUnitId(businessUnitId)
            .versionNumber(3L)
            .build();

        PartyEntity party = PartyEntity.builder().partyId(201L).organisation(false).build();
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId(partyId).organisationFlag(false))
            .address(new AddressDetailsCommon());

        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(minorAccount));
        when(partyRepository.findById(201L)).thenReturn(Optional.of(party));
        BigInteger currentVersion = BigInteger.valueOf(3L);

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> service.updateMinorCreditorAccount(accountId, request, currentVersion, "test.user", "Test User",
                businessUnitId)
        );

        assertEquals("party_details.party_id must be provided", exception.getMessage());
    }

    @Test
    void updateMinorCreditorAccount_invalidPartyIdFormat_throwsIllegalArgumentException() {
        Long accountId = 109L;
        Short businessUnitId = 55;
        CreditorAccountEntity minorAccount = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(201L)
            .businessUnitId(businessUnitId)
            .versionNumber(3L)
            .build();

        PartyEntity party = PartyEntity.builder().partyId(201L).organisation(false).build();
        PatchMinorCreditorAccountRequest request = new PatchMinorCreditorAccountRequest()
            .partyDetails(new PartyDetailsCommon().partyId("ABC").organisationFlag(false))
            .address(new AddressDetailsCommon());

        when(creditorAccountRepository.findByCreditorAccountIdAndBusinessUnitId(accountId, businessUnitId))
            .thenReturn(Optional.of(minorAccount));
        when(partyRepository.findById(201L)).thenReturn(Optional.of(party));

        IllegalArgumentException exception = assertThrows(
            IllegalArgumentException.class,
            () -> service.updateMinorCreditorAccount(
                accountId, request, BigInteger.valueOf(3L), "test.user", "Test User", businessUnitId)
        );

        assertEquals("Invalid party_details.party_id format", exception.getMessage());
    }
}
