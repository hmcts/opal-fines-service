package uk.gov.hmcts.opal.service.opal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.jpa.domain.Specification;
import uk.gov.hmcts.opal.dto.MinorCreditorAccountResponse;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.AssociationType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountPartiesEntity;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorAccountAtAGlanceEntity;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorAccountHeaderEntity;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorEntity;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.generated.model.BusinessUnitSummaryCommon;
import uk.gov.hmcts.opal.generated.model.CreditorAccountTypeReference.DisplayNameEnum;
import uk.gov.hmcts.opal.generated.model.CreditorAccountTypeReference.TypeEnum;
import uk.gov.hmcts.opal.generated.model.CreditorAccountTypeReference;
import uk.gov.hmcts.opal.generated.model.IndividualDetailsCommon;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponseCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountHeaderSummaryResponseFinancials;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchDefendant;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountSearchResultMinorCreditor;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountsSearchResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorSearchRequest;
import uk.gov.hmcts.opal.generated.model.OrganisationDetailsCommon;
import uk.gov.hmcts.opal.generated.model.PartyDetailsCommon;
import uk.gov.hmcts.opal.mapper.MinorCreditorAccountHeaderEntityMapper;
import uk.gov.hmcts.opal.mapper.MinorCreditorAccountResponseMapper;
import uk.gov.hmcts.opal.mapper.MinorCreditorMapper;
import uk.gov.hmcts.opal.mapper.response.MinorCreditorAccountAtAGlanceResponseMapper;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.DefendantAccountRepository;
import uk.gov.hmcts.opal.repository.MinorCreditorAccountAtAGlanceRepository;
import uk.gov.hmcts.opal.repository.MinorCreditorAccountHeaderRepository;
import uk.gov.hmcts.opal.repository.MinorCreditorRepository;
import uk.gov.hmcts.opal.repository.PartyRepository;

@ExtendWith(MockitoExtension.class)
class OpalMinorCreditorServiceTest {

    @Mock
    private MinorCreditorRepository minorCreditorRepository;

    @Mock
    private DefendantAccountRepository defendantAccountRepository;

    @Mock
    private MinorCreditorAccountHeaderRepository minorCreditorAccountHeaderRepository;

    @Mock
    private MinorCreditorAccountHeaderEntityMapper headerSummaryMapper;

    @Mock
    private MinorCreditorAccountAtAGlanceRepository minorCreditorAccountAtAGlanceRepository;

    @Mock
    private CreditorAccountRepository creditorAccountRepository;

    @Mock
    private PartyRepository partyRepository;

    @Mock
    private MinorCreditorAccountResponseMapper responseMapper;

    @Mock
    private MinorCreditorAccountAtAGlanceResponseMapper atAGlanceResponseMapper;

    @Spy
    private final MinorCreditorMapper minorCreditorMapper = Mappers.getMapper(MinorCreditorMapper.class);

    @InjectMocks
    private OpalMinorCreditorService service;

    @Captor
    private ArgumentCaptor<Specification<MinorCreditorEntity>> specCaptor;

    private MinorCreditorEntity entityOrgFalseWithDefendant;
    private MinorCreditorEntity entityOrgTrueWithDefendant;

    @BeforeEach
    void setUp() {
        entityOrgFalseWithDefendant = MinorCreditorEntity.builder()
            .creditorId(104L)
            .accountNumber("12345678A")
            .businessUnitId((short) 10)
            .businessUnitName("Derbyshire")
            .partyId(9000L)
            .organisation(false)
            .addressLine1("Acme House")
            .postCode("MA4 1AL")
            .forenames(null)
            .surname(null)
            .defendantAccountId(201L)
            .defendantOrganisationName(null)
            .defendantFornames("Anna")
            .defendantSurname("Graham")
            .creditorAccountBalance(150)
            .build();

        entityOrgTrueWithDefendant = MinorCreditorEntity.builder()
            .creditorId(105L)
            .accountNumber("12345678")
            .businessUnitId((short) 10)
            .businessUnitName("Derbyshire")
            .partyId(9000L)
            .organisation(true)
            .addressLine1("Acme House")
            .postCode("MA4 1AL")
            .forenames("")
            .surname("")
            .defendantAccountId(202L)
            .defendantOrganisationName(null)
            .defendantFornames(null)
            .defendantSurname(null)
            .creditorAccountBalance(0)
            .build();
    }

    @Test
    void searchMinorCreditors_twoResults_happyPath_mapsAllFields() {
        MinorCreditorSearchRequest criteria = MinorCreditorSearchRequest.builder()
            .businessUnitIds(List.of((short) 10))
            .accountNumber("12345678A")
            .activeAccountsOnly(false)
            .build();

        when(minorCreditorRepository.findAll(Mockito.<Specification<MinorCreditorEntity>>any()))
            .thenReturn(List.of(entityOrgFalseWithDefendant, entityOrgTrueWithDefendant));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(201L, 202L)))
            .thenReturn(List.of(defendantAccount(201L, false), defendantAccount(202L, true)));

        MinorCreditorAccountsSearchResponse response = service.searchMinorCreditors(criteria);

        verify(minorCreditorRepository, times(1)).findAll(specCaptor.capture());
        Specification<MinorCreditorEntity> passedSpec = specCaptor.getValue();
        assertNotNull(passedSpec);

        assertNotNull(response);
        assertEquals(2, response.getCount());
        assertEquals(2, response.getCreditorAccounts().size());

        MinorCreditorAccountSearchResultMinorCreditor a0 = response.getCreditorAccounts().getFirst();
        assertEquals("104", a0.getCreditorAccountId());
        assertEquals("12345678A", a0.getAccountNumber());
        assertFalse(a0.getOrganisation());
        assertNull(a0.getOrganisationName());
        assertNull(a0.getFirstnames());
        assertNull(a0.getSurname());
        assertEquals("Acme House", a0.getAddressLine1());
        assertEquals("MA4 1AL", a0.getPostcode());
        assertEquals("Derbyshire", a0.getBusinessUnitName());
        assertEquals("10", a0.getBusinessUnitId());
        assertEquals(new java.math.BigDecimal("150"), a0.getAccountBalance());

        MinorCreditorAccountSearchDefendant d0 = a0.getDefendant();
        assertNotNull(d0);
        assertEquals("201", d0.getDefendantAccountId());
        assertFalse(d0.getOrganisation());
        assertNull(d0.getOrganisationName());
        assertEquals("Anna", d0.getFirstnames());
        assertEquals("Graham", d0.getSurname());

        MinorCreditorAccountSearchResultMinorCreditor a1 = response.getCreditorAccounts().get(1);
        assertEquals("105", a1.getCreditorAccountId());
        assertEquals("12345678", a1.getAccountNumber());
        assertTrue(a1.getOrganisation());
        assertNull(a1.getOrganisationName());
        assertEquals("", a1.getFirstnames());
        assertEquals("", a1.getSurname());
        assertEquals("Acme House", a1.getAddressLine1());
        assertEquals("MA4 1AL", a1.getPostcode());
        assertEquals("Derbyshire", a1.getBusinessUnitName());
        assertEquals("10", a1.getBusinessUnitId());
        assertEquals(BigDecimal.ZERO, a1.getAccountBalance());

        MinorCreditorAccountSearchDefendant d1 = a1.getDefendant();
        assertNotNull(d1);
        assertEquals("202", d1.getDefendantAccountId());
        assertTrue(d1.getOrganisation());
        assertNull(d1.getOrganisationName());
        assertNull(d1.getFirstnames());
        assertNull(d1.getSurname());

        verify(minorCreditorMapper, times(2)).toCreditorAccountDto(any(MinorCreditorEntity.class), anyMap());
    }

    @Test
    void searchMinorCreditors_emptyResult_returnsCountZeroAndEmptyList() {
        MinorCreditorSearchRequest criteria = MinorCreditorSearchRequest.builder()
            .businessUnitIds(List.of((short) 10))
            .build();

        when(minorCreditorRepository.findAll(Mockito.<Specification<MinorCreditorEntity>>any()))
            .thenReturn(Collections.emptyList());

        MinorCreditorAccountsSearchResponse response = service.searchMinorCreditors(criteria);

        verify(minorCreditorRepository, times(1))
            .findAll(Mockito.<Specification<MinorCreditorEntity>>any());
        assertEquals(0, response.getCount());
        assertNull(response.getCreditorAccounts());
        verifyNoInteractions(defendantAccountRepository);

        verify(minorCreditorMapper, times(0)).toCreditor(any(MinorCreditorAccountSearchCreditor.class));
    }

    @Test
    void searchMinorCreditors_repositoryThrows_exceptionPropagates() {
        MinorCreditorSearchRequest criteria = MinorCreditorSearchRequest
            .builder()
            .businessUnitIds(List.of((short) 10))
            .accountNumber("boom")
            .build();

        RuntimeException failure = new RuntimeException("DB failure");
        when(minorCreditorRepository.findAll(Mockito.<Specification<MinorCreditorEntity>>any()))
            .thenThrow(failure);

        RuntimeException ex = assertThrows(RuntimeException.class,
                                           () -> service.searchMinorCreditors(criteria));
        assertSame(failure, ex);
    }

    @Test
    void searchMinorCreditors_minimalCriteria_buildsSpecAndMapsSingle() {
        MinorCreditorSearchRequest criteria = MinorCreditorSearchRequest
            .builder()
            .businessUnitIds(List.of((short) 10))
            .build();

        when(minorCreditorRepository.findAll(Mockito.<Specification<MinorCreditorEntity>>any()))
            .thenReturn(List.of(entityOrgFalseWithDefendant));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(201L)))
            .thenReturn(List.of(defendantAccount(201L, false)));

        MinorCreditorAccountsSearchResponse response = service.searchMinorCreditors(criteria);

        verify(minorCreditorRepository).findAll(specCaptor.capture());
        Specification<MinorCreditorEntity> spec = specCaptor.getValue();
        assertNotNull(spec);

        assertEquals(1, response.getCount());
        assertEquals("104", response.getCreditorAccounts().getFirst().getCreditorAccountId());

        verify(minorCreditorMapper, times(1)).toCreditorAccountDto(any(MinorCreditorEntity.class), anyMap());
    }

    @Test
    void searchLoadsRepeatedDefendantsOnce() {
        when(minorCreditorRepository.findAll(Mockito.<Specification<MinorCreditorEntity>>any()))
            .thenReturn(List.of(entityOrgFalseWithDefendant, entityOrgFalseWithDefendant));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(201L)))
            .thenReturn(List.of(defendantAccount(201L, false)));

        MinorCreditorAccountsSearchResponse response = service.searchMinorCreditors(
            MinorCreditorSearchRequest.builder().businessUnitIds(List.of((short) 10)).build());

        assertEquals(2, response.getCount());
        assertFalse(response.getCreditorAccounts().getFirst().getDefendant().getOrganisation());
        assertFalse(response.getCreditorAccounts().get(1).getDefendant().getOrganisation());
        verify(defendantAccountRepository).findAllByDefendantAccountIdIn(List.of(201L));
    }

    @Test
    void searchWithoutDefendantsSkipsLookup() {
        when(minorCreditorRepository.findAll(Mockito.<Specification<MinorCreditorEntity>>any()))
            .thenReturn(List.of(MinorCreditorEntity.builder().creditorId(104L).build()));

        MinorCreditorAccountsSearchResponse response = service.searchMinorCreditors(
            MinorCreditorSearchRequest.builder().businessUnitIds(List.of((short) 10)).build());

        assertEquals(1, response.getCount());
        assertNull(response.getCreditorAccounts().getFirst().getDefendant().getDefendantAccountId());
        verifyNoInteractions(defendantAccountRepository);
    }

    @Test
    void searchWithoutDefendantPartyPreventsSuccess() {
        when(minorCreditorRepository.findAll(Mockito.<Specification<MinorCreditorEntity>>any()))
            .thenReturn(List.of(entityOrgFalseWithDefendant));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(201L)))
            .thenReturn(List.of(DefendantAccountEntity.builder()
                .defendantAccountId(201L)
                .parties(List.of(DefendantAccountPartiesEntity.builder()
                    .associationType(AssociationType.PARENT_GUARDIAN)
                    .party(PartyEntity.builder().organisation(false).build()).build()))
                .build()));

        assertThrows(PdplLoggingException.class, () -> service.searchMinorCreditors(
            MinorCreditorSearchRequest.builder().businessUnitIds(List.of((short) 10)).build()));
    }

    private static DefendantAccountEntity defendantAccount(long accountId, boolean organisation) {
        return DefendantAccountEntity.builder()
            .defendantAccountId(accountId)
            .parties(List.of(
                DefendantAccountPartiesEntity.builder()
                    .associationType(AssociationType.PARENT_GUARDIAN)
                    .party(PartyEntity.builder().organisation(!organisation).build()).build(),
                DefendantAccountPartiesEntity.builder()
                    .associationType(AssociationType.DEFENDANT)
                    .party(PartyEntity.builder().organisation(organisation).build()).build()))
            .build();
    }

    @Test
    void getMinorCreditorAccount_happyPath_returnsMappedResponseWithVersion() {
        Long accountId = 99000000000800L;
        Long partyId = 99000000000900L;
        CreditorAccountEntity creditorAccount = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(partyId)
            .versionNumber(7L)
            .build();
        PartyEntity party = PartyEntity.builder().partyId(partyId).build();
        MinorCreditorAccountResponse mappedResponse = new MinorCreditorAccountResponse();
        mappedResponse.setCreditorAccountId(accountId);

        when(creditorAccountRepository.findById(accountId)).thenReturn(Optional.of(creditorAccount));
        when(partyRepository.findById(partyId)).thenReturn(Optional.of(party));
        when(responseMapper.toMinorCreditorAccountResponse(creditorAccount, party)).thenReturn(mappedResponse);

        MinorCreditorAccountResponse response = service.getMinorCreditorAccount(accountId);

        assertSame(mappedResponse, response);
        assertEquals(BigInteger.valueOf(7L), response.getVersion());
        verify(creditorAccountRepository).findById(accountId);
        verify(partyRepository).findById(partyId);
        verify(responseMapper).toMinorCreditorAccountResponse(creditorAccount, party);
    }

    @Test
    void getMinorCreditorAccount_accountNotFound_throwsEntityNotFoundException() {
        Long accountId = 123L;
        when(creditorAccountRepository.findById(accountId)).thenReturn(Optional.empty());

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
            () -> service.getMinorCreditorAccount(accountId));

        assertEquals("Minor creditor account not found: " + accountId, ex.getMessage());
        verify(creditorAccountRepository).findById(accountId);
        verify(responseMapper, Mockito.never()).toMinorCreditorAccountResponse(Mockito.any(), Mockito.any());
    }

    @Test
    void getMinorCreditorAccount_nonMinorCreditor_throwsEntityNotFoundException() {
        Long accountId = 456L;
        CreditorAccountEntity creditorAccount = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MJ)
            .build();

        when(creditorAccountRepository.findById(accountId)).thenReturn(Optional.of(creditorAccount));

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
            () -> service.getMinorCreditorAccount(accountId));

        assertEquals("Account is not a minor creditor account: " + accountId, ex.getMessage());
        verify(responseMapper, Mockito.never()).toMinorCreditorAccountResponse(Mockito.any(), Mockito.any());
    }

    @Test
    void getMinorCreditorAccount_partyNotFound_throwsEntityNotFoundException() {
        Long accountId = 789L;
        Long partyId = 987L;
        CreditorAccountEntity creditorAccount = CreditorAccountEntity.builder()
            .creditorAccountId(accountId)
            .creditorAccountType(CreditorAccountType.MN)
            .minorCreditorPartyId(partyId)
            .build();

        when(creditorAccountRepository.findById(accountId)).thenReturn(Optional.of(creditorAccount));
        when(partyRepository.findById(partyId)).thenReturn(Optional.empty());

        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
            () -> service.getMinorCreditorAccount(accountId));

        assertEquals("Party not found for minor creditor account: " + accountId, ex.getMessage());
        verify(partyRepository).findById(partyId);
        verify(responseMapper, Mockito.never()).toMinorCreditorAccountResponse(Mockito.any(), Mockito.any());
    }

    @Test
    void getHeaderSummary_happyPath_callsCorrectRepositoriesAndMappers() {
        // Arrange
        long id = 99000000000800L;
        long partyId = 99000000000900L;

        MinorCreditorAccountHeaderEntity entity = MinorCreditorAccountHeaderEntity.builder()
            .creditorAccountId(id)
            .creditorAccountNumber("87654321")
            .creditorAccountType(CreditorAccountType.MN)
            .versionNumber(5L)
            .partyId(partyId)
            .title(null)
            .forenames(null)
            .surname(null)
            .organisation(true)
            .organisationName("Minor Creditor Test Ltd")
            .businessUnitId((short) 77)
            .businessUnitName("Camberwell Green")
            .welshLanguage(false)
            .awarded(BigDecimal.ZERO)
            .paidOut(BigDecimal.ZERO)
            .awaitingPayment(BigDecimal.ZERO)
            .outstanding(BigDecimal.ZERO)
            .build();

        PartyEntity party = PartyEntity.builder().partyId(partyId).build();

        when(minorCreditorAccountHeaderRepository.findById(id)).thenReturn(Optional.of(entity));
        when(partyRepository.findById(partyId)).thenReturn(Optional.of(party));
        MinorCreditorAccountHeaderSummaryResponse mapped = buildHeaderSummaryResponse(String.valueOf(id));
        when(headerSummaryMapper.toResponse(entity, party)).thenReturn(mapped);

        // Act
        MinorCreditorAccountHeaderSummaryResponse res = service.getHeaderSummary(id);

        // Assert
        assertSame(mapped, res);
        verify(minorCreditorAccountHeaderRepository, times(1)).findById(id);
        verify(partyRepository, times(1)).findById(partyId);
        verify(headerSummaryMapper).toResponse(entity, party);
    }

    @Test
    void getHeaderSummary_creditorNotFound_throwsEntityNotFoundException_withExpectedMessage() {
        // Arrange
        long missingId = 123456789L;

        when(minorCreditorAccountHeaderRepository.findById(missingId)).thenReturn(Optional.empty());

        // Act
        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
            () -> service.getHeaderSummary(missingId));

        // Assert
        assertNotNull(ex.getMessage());
        assertTrue(ex.getMessage().contains("Minor creditor account not found: " + missingId));

        verify(minorCreditorAccountHeaderRepository, times(1)).findById(missingId);
        verify(headerSummaryMapper, Mockito.never()).toResponse(Mockito.any(), Mockito.any());
    }

    @Test
    void getHeaderSummary_partyNotFound_throwsEntityNotFoundException_withExpectedMessage() {
        // Arrange
        long id = 99000000000801L;
        long missingId = 123456789L;


        MinorCreditorAccountHeaderEntity entity = MinorCreditorAccountHeaderEntity.builder()
            .creditorAccountId(id)
            .creditorAccountNumber("87654322")
            .creditorAccountType(CreditorAccountType.MN)
            .hasAssociatedDefendant(true)
            .versionNumber(null) // verify null -> null
            .partyId(missingId)
            .title("Mr")
            .forenames("John")
            .surname("Smith")
            .organisation(false)
            .organisationName(null)
            .businessUnitId((short) 77)
            .businessUnitName("Camberwell Green")
            .welshLanguage(true)
            .awarded(new BigDecimal("10.00"))
            .paidOut(BigDecimal.ZERO)
            .awaitingPayment(BigDecimal.ZERO)
            .outstanding(BigDecimal.ZERO)
            .build();

        when(minorCreditorAccountHeaderRepository.findById(id)).thenReturn(Optional.of(entity));
        when(partyRepository.findById(missingId)).thenReturn(Optional.empty());

        // Act
        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class,
                                                  () -> service.getHeaderSummary(id));

        // Assert
        assertNotNull(ex.getMessage());
        assertTrue(ex.getMessage().contains("Minor creditor party not found: " + missingId));

        verify(minorCreditorAccountHeaderRepository, times(1)).findById(id);
        verify(partyRepository, times(1)).findById(missingId);
        verify(headerSummaryMapper, Mockito.never()).toResponse(Mockito.any(), Mockito.any());
    }

    @Test
    void getMinorCreditorAtAGlance_happyPath_allFields() {
        // Arrange
        long id = 200L;

        MinorCreditorAccountAtAGlanceEntity creditor = getFullAtAGlanceEntity();

        PartyEntity party = PartyEntity.builder()
            .partyId(100L)
            .organisation(true)
            .organisationName("The Republic")
            .addressLine1("Coruscant")
            .postcode("SP4CE")
            .build();

        PartyEntity defendantParty = PartyEntity.builder()
            .partyId(101L)
            .organisation(true)
            .organisationName("The Empire")
            .build();

        DefendantAccountEntity defendantAccount = DefendantAccountEntity.builder()
            .defendantAccountId(creditor.getDefendantAccountId())
            .parties(List.of(
                DefendantAccountPartiesEntity.builder()
                    .associationType(AssociationType.DEFENDANT)
                    .party(defendantParty)
                    .build()
            ))
            .build();

        when(minorCreditorAccountAtAGlanceRepository.findById(id))
            .thenReturn(Optional.of(creditor));
        when(partyRepository.findById(id))
            .thenReturn(Optional.of(party));
        when(defendantAccountRepository.findByDefendantAccountId(
            creditor.getDefendantAccountId()
        )).thenReturn(Optional.of(defendantAccount));

        MinorCreditorAccountAtAGlanceResponse mapped =
            new MinorCreditorAccountAtAGlanceResponse();

        when(atAGlanceResponseMapper.toDto(creditor, party, defendantParty))
            .thenReturn(mapped);

        // Act
        MinorCreditorAccountAtAGlanceResponse response =
            service.getMinorCreditorAtAGlance(id);

        // Assert
        assertSame(mapped, response);
        assertEquals(
            BigInteger.valueOf(creditor.getVersionNumber()),
            response.getVersion()
        );

        verify(defendantAccountRepository)
            .findByDefendantAccountId(creditor.getDefendantAccountId());
        verify(atAGlanceResponseMapper)
            .toDto(creditor, party, defendantParty);
    }

    @Test
    void getMinorCreditorAtAGlance_withoutDefendant_skipsDefendantLookup() {
        // Arrange
        long id = 200L;

        MinorCreditorAccountAtAGlanceEntity creditor =
            MinorCreditorAccountAtAGlanceEntity.builder()
                .creditorId(1977L)
                .partyId(id)
                .versionNumber(9L)
                .defendantAccountId(null)
                .build();

        PartyEntity party = PartyEntity.builder()
            .partyId(id)
            .organisation(false)
            .forenames("Obi Wan")
            .surname("Kenobi")
            .build();

        MinorCreditorAccountAtAGlanceResponse mapped =
            new MinorCreditorAccountAtAGlanceResponse();

        when(minorCreditorAccountAtAGlanceRepository.findById(id))
            .thenReturn(Optional.of(creditor));
        when(partyRepository.findById(id))
            .thenReturn(Optional.of(party));
        when(atAGlanceResponseMapper.toDto(creditor, party, null))
            .thenReturn(mapped);

        // Act
        MinorCreditorAccountAtAGlanceResponse response =
            service.getMinorCreditorAtAGlance(id);

        // Assert
        assertSame(mapped, response);
        assertEquals(BigInteger.valueOf(9L), response.getVersion());

        verifyNoInteractions(defendantAccountRepository);
        verify(atAGlanceResponseMapper).toDto(creditor, party, null);
    }

    @Test
    void getMinorCreditorAtAGlance_creditorNotFound() {
        // Arrange
        long id = 200L;
        when(minorCreditorAccountAtAGlanceRepository.findById(id)).thenReturn(Optional.empty());

        // Act
        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
            service.getMinorCreditorAtAGlance(id));

        // Assert
        assertEquals("Minor creditor account not found: " + id, ex.getMessage());

        verify(minorCreditorAccountAtAGlanceRepository).findById(id);
    }

    @Test
    void getMinorCreditorAtAGlance_partyNotFound() {
        // Arrange
        long id = 200L;
        when(minorCreditorAccountAtAGlanceRepository.findById(id)).thenReturn(
            Optional.of(getFullAtAGlanceEntity()));
        when(partyRepository.findById(id)).thenReturn(Optional.empty());

        // Act
        EntityNotFoundException ex = assertThrows(EntityNotFoundException.class, () ->
            service.getMinorCreditorAtAGlance(id));

        // Assert
        assertEquals("Party not found: " + id, ex.getMessage());

        verify(partyRepository).findById(id);
    }

    private MinorCreditorAccountAtAGlanceEntity getFullAtAGlanceEntity() {
        return MinorCreditorAccountAtAGlanceEntity.builder()
           .creditorId(1977L)
           .accountNumber("66")
           .payByBacs(true)
           .versionNumber(9L)
           .holdPayout(false)
           .partyId(200L)
           .creditorTitle("Mr")
           .creditorForenames("Obi Wan")
           .creditorSurname("Kenobi")
           .creditorOrganisation(false)
           .addressLine1("Tatooine")
           .postcode("T S4ND")
           .defendantAccountId(66L)
           .defendantAccountNumber("O66")
           .defendantTitle("Senator")
           .defendantForenames("Sheev")
           .defendantSurname("Palpatine")
           .build();
    }

    private MinorCreditorAccountHeaderSummaryResponse buildHeaderSummaryResponse(String creditorAccountId) {
        return MinorCreditorAccountHeaderSummaryResponse.builder()
            .version(BigInteger.valueOf(5L))
            .party(PartyDetailsCommon.builder()
                .partyId("99000000000900")
                .organisationFlag(true)
                .organisationDetails(OrganisationDetailsCommon.builder()
                    .organisationName("Minor Creditor Test Ltd")
                    .build())
                .individualDetails(IndividualDetailsCommon.builder()
                    .title("Mr")
                    .forenames("John")
                    .surname("Smith")
                    .build())
                .build())
            .businessUnit(BusinessUnitSummaryCommon.builder()
                .businessUnitId((short) 77)
                .businessUnitName("Camberwell Green")
                .welshSpeaking("N")
                .build())
            .creditor(MinorCreditorAccountHeaderSummaryResponseCreditor.builder()
                .accountId(creditorAccountId)
                .accountNumber("404")
                .accountType(CreditorAccountTypeReference.builder()
                    .type(TypeEnum.MN)
                    .displayName(DisplayNameEnum.MINOR_CREDITOR)
                    .build())
                .hasAssociatedDefendant(false)
                .build())
            .financials(MinorCreditorAccountHeaderSummaryResponseFinancials.builder()
                .awarded(BigDecimal.ZERO)
                .paidOut(BigDecimal.ZERO)
                .awaitingPayout(BigDecimal.ZERO)
                .outstanding(BigDecimal.ZERO)
                .build())
            .build();
    }
}
