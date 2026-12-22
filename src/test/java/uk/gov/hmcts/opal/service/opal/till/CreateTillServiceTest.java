package uk.gov.hmcts.opal.service.opal.till;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.spring.security.OpalJwtAuthenticationToken;
import uk.gov.hmcts.opal.common.util.SecurityUtil;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.common.user.authorisation.model.Domain;
import uk.gov.hmcts.opal.common.user.authorisation.model.DomainBusinessUnitUsers;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserStateV2;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.MiscellaneousAccountEntity;
import uk.gov.hmcts.opal.entity.PaymentInEntity;
import uk.gov.hmcts.opal.entity.PaymentReceivedFrom;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.TransferSource;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.generated.model.TillsCreateAdditionalInformation;
import uk.gov.hmcts.opal.generated.model.TillsCreateIndividualPayer;
import uk.gov.hmcts.opal.generated.model.TillsCreateOrganisationPayer;
import uk.gov.hmcts.opal.generated.model.TillsCreatePayerDetails;
import uk.gov.hmcts.opal.generated.model.TillsCreatePaymentAdditionalInformation;
import uk.gov.hmcts.opal.generated.model.TillsCreatePaymentDetails;
import uk.gov.hmcts.opal.generated.model.TillsCreatePaymentIn;
import uk.gov.hmcts.opal.generated.model.TillsCreatePayerType;
import uk.gov.hmcts.opal.generated.model.TillsCreateRequest;
import uk.gov.hmcts.opal.mapper.till.CreateTillMapper;
import uk.gov.hmcts.opal.repository.BusinessUnitRepository;
import uk.gov.hmcts.opal.repository.MiscellaneousAccountRepository;
import uk.gov.hmcts.opal.repository.PaymentInRepository;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.gov.hmcts.opal.repository.TillRepository;
import uk.gov.hmcts.opal.service.UserStateService;
import uk.gov.hmcts.opal.service.report.PreAllocatedCashTillService;
import tools.jackson.databind.ObjectMapper;

@ExtendWith(MockitoExtension.class)
class CreateTillServiceTest {

    private static final short BUSINESS_UNIT_ID = 10;
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 9, 14, 10, 30);

    @Mock
    private TillRepository tillRepository;

    @Mock
    private PaymentInRepository paymentInRepository;

    @Mock
    private BusinessUnitRepository businessUnitRepository;

    @Mock
    private PartyRepository partyRepository;

    @Mock
    private MiscellaneousAccountRepository miscellaneousAccountRepository;

    @Mock
    private PreAllocatedCashTillService preAllocatedCashTillService;

    @Mock
    private UserStateService userStateService;

    @Mock
    private CreateTillMapper createTillMapper;

    @Mock
    private OpalJwtAuthenticationToken authToken;

    @Mock
    private UserStateV2 userState;

    private MockedStatic<SecurityUtil> securityUtil;
    private CreateTillService service;

    @BeforeEach
    void setUp() {
        securityUtil = mockStatic(SecurityUtil.class);
        service = new CreateTillService(
            tillRepository,
            paymentInRepository,
            businessUnitRepository,
            partyRepository,
            miscellaneousAccountRepository,
            preAllocatedCashTillService,
            userStateService,
            createTillMapper,
            new ObjectMapper(),
            Clock.fixed(Instant.parse("2026-09-14T10:30:00Z"), ZoneOffset.UTC));
    }

    @AfterEach
    void tearDown() {
        securityUtil.close();
    }

    @Test
    void createTill_persistsManualTillPaymentsAndPreAllocatedReport() {
        // Arrange
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final TillsCreateRequest request = request(
            TillsCreateAdditionalInformation.builder()
                .paymentReference("reference-123")
                .build(),
            finesPayment(99L),
            finesPayment(100L));
        final ArgumentCaptor<List<PaymentInEntity>> paymentsCaptor = ArgumentCaptor.captor();
        final ArgumentCaptor<String> additionalInformationCaptor = ArgumentCaptor.forClass(String.class);

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(eq(businessUnit), eq("BU10USER"), eq("Test User"), eq((short) 42),
            eq(new BigDecimal("25.00")), eq((short) 2), eq(NOW))).thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);

        // Act
        service.createTill(request);

        // Assert
        verify(createTillMapper).toTillEntity(businessUnit, "BU10USER", "Test User", (short) 42,
            new BigDecimal("25.00"), (short) 2, NOW);
        verify(tillRepository).save(persistedTill);

        verify(paymentInRepository).saveAll(paymentsCaptor.capture());
        List<PaymentInEntity> payments = paymentsCaptor.getValue();
        assertThat(payments).hasSize(2);
        verify(createTillMapper, times(2)).toPaymentIn(any(), eq(persistedTill), eq(NOW),
            additionalInformationCaptor.capture(), any(), any());
        assertThat(additionalInformationCaptor.getAllValues().getFirst())
            .contains("\"payment_received_from\":\"D\"")
            .contains("\"additional_information\"")
            .contains("\"payment_reference\":\"reference-123\"")
            .doesNotContain("\"transfer_source\"");

        verify(preAllocatedCashTillService).createPreAllocatedReportInstance(
            persistedTill.getTillId(), 7L, "Test User");
    }

    @Test
    void createTill_storesTransferSourceCodeWithoutChangingTheRequest() {
        // Arrange
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final TillsCreateAdditionalInformation additionalInformation = TillsCreateAdditionalInformation.builder()
            .transferSource(TillsCreateAdditionalInformation.TransferSourceEnum.NAT_WEST)
            .build();
        final ArgumentCaptor<String> additionalInformationCaptor = ArgumentCaptor.forClass(String.class);

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);
        when(createTillMapper.toTransferSource(TillsCreateAdditionalInformation.TransferSourceEnum.NAT_WEST))
            .thenReturn(TransferSource.NAT_WEST);

        // Act
        service.createTill(request(additionalInformation, finesPayment(99L)));

        // Assert
        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW),
            additionalInformationCaptor.capture(), any(), any());
        assertThat(additionalInformationCaptor.getValue())
            .contains("\"transfer_source\":\"NATWEST\"")
            .doesNotContain("\"transfer_source\":\"NatWest\"");
        assertThat(additionalInformation.getTransferSource())
            .isEqualTo(TillsCreateAdditionalInformation.TransferSourceEnum.NAT_WEST);
    }

    @Test
    void createTill_storesCodedSuspenseReasonForSuspensePayment() {
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final ArgumentCaptor<String> additionalInformationCaptor = ArgumentCaptor.forClass(String.class);

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);
        when(createTillMapper.toIndividualParty(any())).thenReturn(PartyEntity.builder()
            .organisation(false)
            .forenames("Jane")
            .surname("Doe")
            .build());
        when(partyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(miscellaneousAccountRepository.save(any())).thenReturn(
            MiscellaneousAccountEntity.builder().miscellaneousAccountId(456L).build());
        when(miscellaneousAccountRepository.getNextAccountNumber(BUSINESS_UNIT_ID)).thenReturn("M123456A");

        service.createTill(request(
            suspenseAdditionalInformation(TillsCreateAdditionalInformation.SuspenseReasonCodeEnum.FINES_OVERPAYMENT),
            payment(TillsCreatePaymentDetails.DestinationTypeEnum.SUSPENSE, null)));

        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW),
            additionalInformationCaptor.capture(), any(), any());
        assertThat(additionalInformationCaptor.getValue())
            .contains("\"suspense_reason_code\":\"OF\"")
            .doesNotContain("\"suspense_reason_code\":\"Fines Overpayment\"");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void createTill_rejectsMissingUserName(String name) {
        givenPermission();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID))
            .thenReturn(Optional.of(BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build()));
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.getName()).thenReturn(name);
        TillsCreateRequest request = request(finesPayment(99L));

        assertThatThrownBy(() -> service.createTill(request))
            .isInstanceOfSatisfying(ResponseStatusException.class, exception -> {
                assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
                assertThat(exception.getReason()).isEqualTo("Authenticated user name is missing or blank");
            });

        verifyNoPersistence();
    }

    @ParameterizedTest
    @EnumSource(value = TillsCreatePaymentDetails.DestinationTypeEnum.class, names = {"SUSPENSE", "COURT_FEE"})
    void createTill_supportsCourtFeeAndQualifyingSuspenseDestinations(
        TillsCreatePaymentDetails.DestinationTypeEnum destinationType) {
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final ArgumentCaptor<String> additionalInformationCaptor = ArgumentCaptor.forClass(String.class);
        final TillsCreateRequest request = request(
            suspenseAdditionalInformation(TillsCreateAdditionalInformation.SuspenseReasonCodeEnum.FINES_OVERPAYMENT),
            payment(destinationType, null));

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);
        when(createTillMapper.toIndividualParty(any())).thenReturn(PartyEntity.builder()
            .organisation(false)
            .forenames("Jane")
            .surname("Doe")
            .build());
        when(partyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(miscellaneousAccountRepository.save(any()))
            .thenReturn(MiscellaneousAccountEntity.builder().miscellaneousAccountId(456L).build())
            .thenReturn(MiscellaneousAccountEntity.builder().miscellaneousAccountId(789L).build());
        when(miscellaneousAccountRepository.getNextAccountNumber(BUSINESS_UNIT_ID))
            .thenReturn("M123456A")
            .thenReturn("M123457A");

        service.createTill(request);

        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW), additionalInformationCaptor.capture(),
            eq(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS), eq("456"));
        assertThat(additionalInformationCaptor.getValue())
            .doesNotContain("\"payer_type\"")
            .doesNotContain("\"payer_details\"");
        verify(partyRepository).save(any(PartyEntity.class));
        verify(miscellaneousAccountRepository).save(any(MiscellaneousAccountEntity.class));
        verify(miscellaneousAccountRepository).getNextAccountNumber(BUSINESS_UNIT_ID);
        verify(preAllocatedCashTillService).createPreAllocatedReportInstance(
            persistedTill.getTillId(), 7L, "Test User");
    }

    @Test
    void createTill_doesNotCreateDurablePayerRecordsForFinesOnlyPayments() {
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);

        service.createTill(request(finesPayment(99L)));

        verify(partyRepository, never()).save(any());
        verify(miscellaneousAccountRepository, never()).save(any());
        verify(miscellaneousAccountRepository, never()).getNextAccountNumber(any());
    }

    @Test
    void createTill_createsDurableAssociationsForCourtFeeAndQualifyingSuspensePayments() {
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final TillsCreateRequest request = request(
            suspenseAdditionalInformation(TillsCreateAdditionalInformation.SuspenseReasonCodeEnum.FINES_OVERPAYMENT),
            payment(TillsCreatePaymentDetails.DestinationTypeEnum.COURT_FEE, null),
            payment(TillsCreatePaymentDetails.DestinationTypeEnum.SUSPENSE, null));

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);
        when(createTillMapper.toIndividualParty(any())).thenReturn(PartyEntity.builder()
            .organisation(false)
            .forenames("Jane")
            .surname("Doe")
            .build());
        when(partyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(miscellaneousAccountRepository.save(any()))
            .thenReturn(MiscellaneousAccountEntity.builder().miscellaneousAccountId(456L).build())
            .thenReturn(MiscellaneousAccountEntity.builder().miscellaneousAccountId(789L).build());
        when(miscellaneousAccountRepository.getNextAccountNumber(BUSINESS_UNIT_ID))
            .thenReturn("M123456A")
            .thenReturn("M123457A");

        service.createTill(request);

        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(),
            eq(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS), eq("456"));
        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(),
            eq(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS), eq("789"));
        verify(partyRepository, times(2)).save(any(PartyEntity.class));
        verify(miscellaneousAccountRepository, times(2)).save(any(MiscellaneousAccountEntity.class));
        verify(miscellaneousAccountRepository, times(2)).getNextAccountNumber(BUSINESS_UNIT_ID);
    }

    @Test
    void createTill_createsOrganisationPartyWithoutIndividualNames() {
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final TillsCreateRequest request = request((TillsCreateAdditionalInformation) null,
            payment(TillsCreatePaymentDetails.DestinationTypeEnum.COURT_FEE, null,
                organisationAdditionalInformation()));
        final ArgumentCaptor<PartyEntity> partyCaptor = ArgumentCaptor.forClass(PartyEntity.class);

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);
        when(createTillMapper.toOrganisationParty(any())).thenReturn(PartyEntity.builder()
            .organisation(true)
            .organisationName("Acme Corp")
            .build());
        when(partyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(miscellaneousAccountRepository.save(any())).thenReturn(
            MiscellaneousAccountEntity.builder().miscellaneousAccountId(789L).build());
        when(miscellaneousAccountRepository.getNextAccountNumber(BUSINESS_UNIT_ID)).thenReturn("M123456A");

        service.createTill(request);

        verify(partyRepository).save(partyCaptor.capture());
        PartyEntity createdParty = partyCaptor.getValue();
        assertThat(createdParty.isOrganisation()).isTrue();
        assertThat(createdParty.getOrganisationName()).isEqualTo("Acme Corp");
        assertThat(createdParty.getForenames()).isNull();
        assertThat(createdParty.getSurname()).isNull();
    }

    @Test
    void createTill_createsUnidentifiedSuspensePaymentWithoutDurablePayerAssociation() {
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final TillsCreateRequest request = request(
            suspenseAdditionalInformation(TillsCreateAdditionalInformation.SuspenseReasonCodeEnum.UNIDENTIFIED_AMOUNT),
            payment(TillsCreatePaymentDetails.DestinationTypeEnum.SUSPENSE, null, null));

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);

        service.createTill(request);

        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), eq(null), eq(null));
        verify(partyRepository, never()).save(any());
        verify(miscellaneousAccountRepository, never()).save(any());
        verify(miscellaneousAccountRepository, never()).getNextAccountNumber(any());
    }

    @Test
    void createTill_doesNotCreateUnidentifiedSuspenseAssociationInMixedTill() {
        final BusinessUnitEntity businessUnit = BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build();
        final TillEntity persistedTill = TillEntity.builder().tillId(123L).businessUnit(businessUnit).build();
        final TillsCreateRequest request = request(
            suspenseAdditionalInformation(TillsCreateAdditionalInformation.SuspenseReasonCodeEnum.UNIDENTIFIED_AMOUNT),
            payment(TillsCreatePaymentDetails.DestinationTypeEnum.COURT_FEE, null, individualAdditionalInformation()),
            payment(TillsCreatePaymentDetails.DestinationTypeEnum.SUSPENSE, null, null));

        givenPermission();
        givenUserDetails();
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(businessUnit));
        when(tillRepository.getNextTillNumber(BUSINESS_UNIT_ID)).thenReturn(42L);
        when(createTillMapper.toTillEntity(any(), anyString(), anyString(), any(), any(), any(), any()))
            .thenReturn(persistedTill);
        when(tillRepository.save(persistedTill)).thenReturn(persistedTill);
        when(createTillMapper.toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), any(), any()))
            .thenReturn(PaymentInEntity.builder().build());
        when(createTillMapper.toPaymentReceivedFrom(
            TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)).thenReturn(PaymentReceivedFrom.DEFENDANT);
        when(createTillMapper.toIndividualParty(any())).thenReturn(PartyEntity.builder()
            .organisation(false)
            .forenames("Jane")
            .surname("Doe")
            .build());
        when(partyRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(miscellaneousAccountRepository.save(any())).thenReturn(
            MiscellaneousAccountEntity.builder().miscellaneousAccountId(456L).build());
        when(miscellaneousAccountRepository.getNextAccountNumber(BUSINESS_UNIT_ID)).thenReturn("M123456A");

        service.createTill(request);

        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(),
            eq(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS), eq("456"));
        verify(createTillMapper).toPaymentIn(any(), eq(persistedTill), eq(NOW), anyString(), eq(null), eq(null));
        verify(partyRepository, times(1)).save(any(PartyEntity.class));
        verify(miscellaneousAccountRepository, times(1)).save(any(MiscellaneousAccountEntity.class));
    }

    @Test
    void createTill_rejectsFinesPaymentWithoutDefendantAccount() {
        final TillsCreateRequest request = request(finesPayment(null));

        givenPermission();

        assertThatThrownBy(() -> service.createTill(request))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("defendant_account_id is required");

        verifyNoPersistence();
    }

    @Test
    void createTill_rejectsMorePaymentsThanCanBeStoredInTillCount() {
        TillsCreatePaymentIn payment = finesPayment(99L);
        TillsCreateRequest request = TillsCreateRequest.builder()
            .businessUnitId(BUSINESS_UNIT_ID)
            .paymentsIn(Collections.nCopies(Short.MAX_VALUE + 1, payment))
            .build();

        givenPermission();

        assertThatThrownBy(() -> service.createTill(request))
            .isInstanceOf(ResponseStatusException.class)
            .hasMessageContaining("A till cannot contain more than " + Short.MAX_VALUE + " payments");

        verifyNoPersistence();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    void createTill_rejectsMissingOrBlankBusinessUnitUserId(String identifier) {
        givenPermission();
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.getName()).thenReturn("Test User");
        when(businessUnitRepository.findById(BUSINESS_UNIT_ID)).thenReturn(Optional.of(
            BusinessUnitEntity.builder().businessUnitId(BUSINESS_UNIT_ID).build()));
        when(userState.getDomainBusinessUnitUsers(Domain.FINES)).thenReturn(
            DomainBusinessUnitUsers.builder().businessUnitUsers(List.of(
                new BusinessUnitUser(identifier, BUSINESS_UNIT_ID, Collections.emptySet()))).build());

        assertThatThrownBy(() -> service.createTill(request(finesPayment(99L))))
            .isInstanceOf(AccessDeniedException.class);

        verifyNoPersistence();
    }

    private void verifyNoPersistence() {
        verify(tillRepository, never()).getNextTillNumber(any());
        verify(tillRepository, never()).save(any());
        verify(paymentInRepository, never()).saveAll(any());
        verify(partyRepository, never()).save(any());
        verify(miscellaneousAccountRepository, never()).save(any());
        verify(miscellaneousAccountRepository, never()).getNextAccountNumber(any());
        verify(preAllocatedCashTillService, never()).createPreAllocatedReportInstance(any(), any(), any());
    }

    private void givenPermission() {
        securityUtil.when(SecurityUtil::getOpalJwtAuthenticationTokenForCurrentUser).thenReturn(authToken);
        when(authToken.hasPermissionInBusinessUnit(FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS, BUSINESS_UNIT_ID))
            .thenReturn(true);
    }

    private void givenUserDetails() {
        when(userStateService.getUserStateFromSecurityContext()).thenReturn(userState);
        when(userState.getUserId()).thenReturn(7L);
        when(userState.getName()).thenReturn("Test User");
        when(userState.getDomainBusinessUnitUsers(Domain.FINES)).thenReturn(
            DomainBusinessUnitUsers.builder().businessUnitUsers(List.of(
                new BusinessUnitUser("OTHERBU", (short) 20, Collections.emptySet()),
                new BusinessUnitUser("BU10USER", BUSINESS_UNIT_ID, Collections.emptySet()))).build());
    }

    private static TillsCreateRequest request(TillsCreatePaymentIn... payments) {
        return request(null, payments);
    }

    private static TillsCreateRequest request(TillsCreateAdditionalInformation additionalInformation,
                                              TillsCreatePaymentIn... payments) {
        return TillsCreateRequest.builder()
            .businessUnitId(BUSINESS_UNIT_ID)
            .paymentsIn(List.of(payments))
            .additionalInformation(additionalInformation)
            .build();
    }

    private static TillsCreatePaymentIn finesPayment(Long defendantAccountId) {
        return payment(TillsCreatePaymentDetails.DestinationTypeEnum.FINES, defendantAccountId);
    }

    private static TillsCreatePaymentIn payment(TillsCreatePaymentDetails.DestinationTypeEnum destinationType,
                                                Long defendantAccountId) {
        TillsCreatePaymentAdditionalInformation paymentAdditionalInformation = null;
        if (destinationType == TillsCreatePaymentDetails.DestinationTypeEnum.COURT_FEE
            || destinationType == TillsCreatePaymentDetails.DestinationTypeEnum.SUSPENSE) {
            paymentAdditionalInformation = individualAdditionalInformation();
        }
        return payment(destinationType, defendantAccountId, paymentAdditionalInformation);
    }

    private static TillsCreatePaymentIn payment(TillsCreatePaymentDetails.DestinationTypeEnum destinationType,
                                                Long defendantAccountId,
                                                TillsCreatePaymentAdditionalInformation additionalInformation) {
        return TillsCreatePaymentIn.builder()
            .defendantAccountId(defendantAccountId)
            .paymentDetails(TillsCreatePaymentDetails.builder()
                .amount(new BigDecimal("12.50"))
                .method(TillsCreatePaymentDetails.MethodEnum.NOTES_COINS)
                .destinationType(destinationType)
                .allocationType("FULL")
                .additionalInformation(TillsCreatePaymentDetails.AdditionalInformationEnum.DEFENDANT)
                .build())
            .additionalInformation(additionalInformation)
            .build();
    }

    private static TillsCreateAdditionalInformation suspenseAdditionalInformation(
        TillsCreateAdditionalInformation.SuspenseReasonCodeEnum suspenseReasonCode) {
        return TillsCreateAdditionalInformation.builder()
            .suspenseReasonCode(suspenseReasonCode)
            .build();
    }

    private static TillsCreatePaymentAdditionalInformation organisationAdditionalInformation() {
        return TillsCreatePaymentAdditionalInformation.builder()
            .payerType(TillsCreatePayerType.ORGANISATION)
            .payerDetails(TillsCreatePayerDetails.builder()
                .organisation(TillsCreateOrganisationPayer.builder()
                    .organisationName("Acme Corp")
                    .build())
                .addressLine1("20 Example Road")
                .postcode("CD3 4EF")
                .build())
            .build();
    }

    private static TillsCreatePaymentAdditionalInformation individualAdditionalInformation() {
        return TillsCreatePaymentAdditionalInformation.builder()
            .payerType(TillsCreatePayerType.INDIVIDUAL)
            .payerDetails(TillsCreatePayerDetails.builder()
                .individual(TillsCreateIndividualPayer.builder()
                    .forenames("Jane")
                    .surname("Doe")
                    .title("Ms")
                    .build())
                .addressLine1("10 Sample Street")
                .postcode("AB1 2CD")
                .build())
            .build();
    }

}
