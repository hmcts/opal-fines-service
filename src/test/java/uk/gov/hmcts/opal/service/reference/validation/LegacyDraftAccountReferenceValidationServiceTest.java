package uk.gov.hmcts.opal.service.reference.validation;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.util.JsonPathUtil.createDocContext;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.opal.entity.LocalJusticeAreaLegacyEntity;
import uk.gov.hmcts.opal.entity.LocalJusticeAreaTypeLegacy;
import uk.gov.hmcts.opal.entity.ProsecutorLegacyEntity;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;
import uk.gov.hmcts.opal.exception.InvalidReferenceValidationException;
import uk.gov.hmcts.opal.repository.CourtLiteRepository;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.LocalJusticeAreaLegacyRepository;
import uk.gov.hmcts.opal.repository.OffenceRepository;
import uk.gov.hmcts.opal.repository.ProsecutorLegacyRepository;
import uk.gov.hmcts.opal.repository.ResultLegacyRepository;
import uk.gov.hmcts.opal.util.JsonPathUtil;
import uk.gov.hmcts.opal.util.JsonPathUtil.DocContext;

@ExtendWith(MockitoExtension.class)
public class LegacyDraftAccountReferenceValidationServiceTest {
    private static final short BUSINESS_UNIT_ID = 78;

    @Mock
    private OpalDraftAccountReferenceValidationService delegateService;

    @Mock
    private CourtLiteRepository courtLiteRepository;

    @Mock
    private OffenceRepository offenceRepository;

    @Mock
    private ResultLegacyRepository resultRepository;

    @Mock
    private CreditorAccountRepository creditorAccountRepository;

    @Mock
    private LocalJusticeAreaLegacyRepository localJusticeAreaLegacyRepository;

    @Mock
    private ProsecutorLegacyRepository prosecutorLegacyRepository;

    @InjectMocks
    private LegacyDraftAccountReferenceValidationService validationService;

    @Test
    void validateReferences_correctlyDelegatesToOpalService() {
        try (MockedStatic<JsonPathUtil> jsonPathUtil = mockStatic(JsonPathUtil.class)) {
            // Arrange
            String accountJson = "{}";
            DocContext docContext = mock(DocContext.class);
            jsonPathUtil.when(() -> createDocContext(accountJson, "DraftAccountReferenceValidationService"))
                .thenReturn(docContext);

            // Act
            validationService.validateReferences(BUSINESS_UNIT_ID, accountJson);

            // Assert
            verify(delegateService, times(1)).validateEnforcementCourt(eq(docContext), anyList());
        }
    }

    @Test
    void validateReferences_usesConfiguredResultRepositoryForImpositionsAndEnforcements() {
        when(resultRepository.findById("FINE")).thenReturn(Optional.of(ResultLegacyEntity.builder()
            .active(true)
            .imposition(true)
            .build()));
        when(resultRepository.findById("ENF")).thenReturn(Optional.of(ResultLegacyEntity.builder()
            .active(true)
            .enforcement(true)
            .build()));
        String accountJson = """
            {
              "offences": [{"impositions": [{"result_id": "FINE"}]}],
              "payment_terms": {"enforcements": [{"result_id": "ENF"}]}
            }
            """;

        assertDoesNotThrow(() -> validationService.validateReferences(BUSINESS_UNIT_ID, accountJson));

        verify(resultRepository).findById("FINE");
        verify(resultRepository).findById("ENF");
    }

    @Test
    void validateReferences_checksLegacyOffenceIdForBusinessUnit() {
        when(offenceRepository.existsByOffenceIdAvailableToBusinessUnit(32767L, BUSINESS_UNIT_ID))
            .thenReturn(true);

        assertDoesNotThrow(() -> validationService.validateReferences(BUSINESS_UNIT_ID, """
            {"offences":[{"offence_id":32767}]}
            """));

        verify(offenceRepository).existsByOffenceIdAvailableToBusinessUnit(32767L, BUSINESS_UNIT_ID);
    }

    @Test
    void validateReferences_reportsUnknownLegacyOffenceId() {
        when(offenceRepository.existsByOffenceIdAvailableToBusinessUnit(32767L, BUSINESS_UNIT_ID))
            .thenReturn(false);

        InvalidReferenceValidationException exception = assertThrows(InvalidReferenceValidationException.class,
            () -> validationService.validateReferences(BUSINESS_UNIT_ID, """
                {"offences":[{"offence_id":32767}]}
                """));

        assertTrue(exception.getMessage().contains(
            "account.offences[0].offence_id: offence id 32767 does not exist"));
        verify(offenceRepository).existsByOffenceIdAvailableToBusinessUnit(32767L, BUSINESS_UNIT_ID);
    }

    @Test
    void validateReferences_looksUpNumericKeyInLegacyRepositories() {
        LocalJusticeAreaLegacyEntity localJusticeArea = LocalJusticeAreaLegacyEntity.builder()
            .localJusticeAreaId((short) 9210)
            .ljaType(LocalJusticeAreaTypeLegacy.LJA)
            .name("Legacy Local Justice Area")
            .build();
        ProsecutorLegacyEntity prosecutor = ProsecutorLegacyEntity.builder()
            .prosecutorId((short) 9210)
            .name("Legacy Prosecutor")
            .build();
        when(localJusticeAreaLegacyRepository.findById((short) 9210)).thenReturn(Optional.of(localJusticeArea));
        when(prosecutorLegacyRepository.findById((short) 9210)).thenReturn(Optional.of(prosecutor));

        assertDoesNotThrow(() -> validationService.validateReferences(BUSINESS_UNIT_ID, """
            {
              "account_type": "Fine",
              "originator_type": "TFO",
              "originator_id": "9210",
              "originator_name": "Legacy Local Justice Area"
            }
            """));
        assertDoesNotThrow(() -> validationService.validateReferences(BUSINESS_UNIT_ID, """
            {
              "account_type": "Fixed Penalty",
              "originator_type": "FP",
              "originator_id": "9210",
              "originator_name": "Legacy Prosecutor"
            }
            """));

        verify(localJusticeAreaLegacyRepository).findById((short) 9210);
        verify(prosecutorLegacyRepository).findById((short) 9210);
    }

    @Test
    void validateReferences_acceptsCrownCourtAndRejectsDisallowedLjaType() {
        when(localJusticeAreaLegacyRepository.findById((short) 9210)).thenReturn(Optional.of(
            LocalJusticeAreaLegacyEntity.builder().ljaType(LocalJusticeAreaTypeLegacy.CRWCRT)
                .name("Legacy Court").build()));
        when(localJusticeAreaLegacyRepository.findById((short) 9211)).thenReturn(Optional.of(
            LocalJusticeAreaLegacyEntity.builder().ljaType(LocalJusticeAreaTypeLegacy.SJCRT)
                .name("Legacy Court").build()));

        String account = """
            {"account_type":"Fine", "originator_type":"NEW", "originator_id":"%s",
             "originator_name":"Legacy Court"}
            """;
        assertDoesNotThrow(() -> validationService.validateReferences(BUSINESS_UNIT_ID, account.formatted("9210")));
        InvalidReferenceValidationException exception = assertThrows(InvalidReferenceValidationException.class,
            () -> validationService.validateReferences(BUSINESS_UNIT_ID, account.formatted("9211")));
        assertTrue(exception.getMessage().contains("local justice area id 9211 does not exist"));
    }

    @Test
    void findProsecutorName_returnsEmptyWhenKeyIsNotNumeric() {
        org.junit.jupiter.api.Assertions.assertTrue(validationService.findProsecutorName("001X").isEmpty());
    }
}
