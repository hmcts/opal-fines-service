package uk.gov.hmcts.opal.service.opal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1B_1_1;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1B_1_1_ENABLED_PROPERTY;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY;

import com.launchdarkly.sdk.LDContext;
import com.launchdarkly.sdk.server.interfaces.LDClientInterface;
import jakarta.persistence.EntityNotFoundException;
import java.math.BigInteger;
import java.time.Clock;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.env.MockEnvironment;
import uk.gov.hmcts.opal.common.launchdarkly.config.LaunchDarklyProperties;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.dto.DefendantAccountHeaderSummary;
import uk.gov.hmcts.opal.dto.GetMajorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountHeaderViewEntity;
import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorAccountHeaderEntity;
import uk.gov.hmcts.opal.mapper.AbstractMapperTest;
import uk.gov.hmcts.opal.mapper.DefendantAccountHeaderSummaryMapper;
import uk.gov.hmcts.opal.mapper.MajorCreditorAccountHeaderEntityMapper;
import uk.gov.hmcts.opal.repository.MajorCreditorAccountHeaderRepository;
import uk.gov.hmcts.opal.service.persistence.DefendantAccountHeaderViewRepositoryService;

@ExtendWith(MockitoExtension.class)
class OpalHeaderSummaryServiceTest extends AbstractMapperTest {

    private final LDClientInterface ldClient = mock(LDClientInterface.class);
    private final LaunchDarklyProperties launchDarklyProperties = new LaunchDarklyProperties();
    private final MockEnvironment featureEnvironment = new MockEnvironment();

    @Spy
    private FeatureToggleApi featureToggleApi =
        new FeatureToggleApi(ldClient, launchDarklyProperties, featureEnvironment, Clock.systemUTC());

    @Mock
    private DefendantAccountHeaderViewRepositoryService defendantAccountHeaderViewRepositoryService;

    @Mock
    private MajorCreditorAccountHeaderRepository majorCreditorAccountHeaderRepository;

    @Autowired
    @Spy
    private DefendantAccountHeaderSummaryMapper defendantAccountHeaderSummaryMapper;

    @Autowired
    @Spy
    private MajorCreditorAccountHeaderEntityMapper majorCreditorAccountHeaderEntityMapper;

    @InjectMocks
    private OpalDefendantAccountService defendantService;

    @InjectMocks
    private OpalMajorCreditorAccountService majorCreditorService;

    @ParameterizedTest
    @CsvSource(value = {
        "true, true, Y", "true, false, N", "true, null, N",
        "false, true, Y", "false, false, N", "false, null, N"
    }, nullValues = "null")
    void headers_useConfiguredFallbackOrDefault(boolean clientEnabled, Boolean configuredFallback, String expected) {
        launchDarklyProperties.setEnabled(clientEnabled);
        launchDarklyProperties.setSdkKey("header-test-key");
        if (configuredFallback != null) {
            featureEnvironment.setProperty(RELEASE_1B_1_1_ENABLED_PROPERTY, configuredFallback.toString());
        }
        if (clientEnabled) {
            when(ldClient.boolVariation(eq(RELEASE_1B_1_1), any(LDContext.class), anyBoolean()))
                .thenAnswer(invocation -> invocation.getArgument(2));
        }
        when(defendantAccountHeaderViewRepositoryService.getHeaderViewById(77L))
            .thenReturn(DefendantAccountHeaderViewEntity.builder().welshLanguage(true).version(1L).build());
        when(majorCreditorAccountHeaderRepository.findById(101L))
            .thenReturn(Optional.of(MajorCreditorAccountHeaderEntity.builder()
                .welshLanguage(true).versionNumber(1L).build()));

        assertEquals(expected,
            defendantService.getHeaderSummary(77L).getResponse().getBusinessUnitSummary().getWelshSpeaking());
        assertEquals(expected,
            majorCreditorService.getHeaderSummary(101L).getBusinessUnitDetails().getWelshSpeaking());
        if (!clientEnabled) {
            verifyNoInteractions(ldClient);
        }
    }

    @ParameterizedTest
    @CsvSource(value = {
        "true, true, Y", "true, false, N", "true, null, N",
        "false, true, N", "false, false, N", "false, null, N"
    }, nullValues = "null")
    void defendantHeader_usesReleaseFlag(boolean enabled, Boolean welshLanguage, String expected) {
        DefendantAccountHeaderViewEntity entity = DefendantAccountHeaderViewEntity.builder()
            .defendantAccountId(77L)
            .accountNumber("177A")
            .businessUnitId((short) 78)
            .welshLanguage(welshLanguage)
            .allowWriteoffs(true)
            .version(12L)
            .build();
        when(defendantAccountHeaderViewRepositoryService.getHeaderViewById(77L)).thenReturn(entity);
        doReturn(enabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1B_1_1, RELEASE_1B_1_1_ENABLED_PROPERTY, false);
        doReturn(true).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1C_WRITE_OFF, RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY, false);

        DefendantAccountHeaderSummary result = defendantService.getHeaderSummary(77L);

        assertEquals(expected, result.getResponse().getBusinessUnitSummary().getWelshSpeaking());
        assertEquals(Boolean.TRUE, result.getResponse().getAllowWriteoffs());
        assertEquals("177A", result.getResponse().getAccountNumber());
        assertEquals(BigInteger.valueOf(12), result.getVersion());
        verify(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1B_1_1, RELEASE_1B_1_1_ENABLED_PROPERTY, false);
    }

    @ParameterizedTest
    @CsvSource(value = {
        "MJ, true, true, Y", "MJ, true, false, N", "MJ, true, null, N",
        "MJ, false, true, N", "MJ, false, false, N", "MJ, false, null, N",
        "CF, true, true, Y", "CF, true, false, N", "CF, true, null, N",
        "CF, false, true, N", "CF, false, false, N", "CF, false, null, N"
    }, nullValues = "null")
    void creditorHeader_usesReleaseFlag(CreditorAccountType type, boolean enabled,
                                       Boolean welshLanguage, String expected) {

        MajorCreditorAccountHeaderEntity entity = MajorCreditorAccountHeaderEntity.builder()
            .creditorAccountId(101L)
            .creditorAccountNumber("12345678")
            .creditorAccountType(type)
            .businessUnitId((short) 77)
            .welshLanguage(welshLanguage)
            .versionNumber(8L)
            .build();
        when(majorCreditorAccountHeaderRepository.findById(101L)).thenReturn(Optional.of(entity));
        when(featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1B_1_1, RELEASE_1B_1_1_ENABLED_PROPERTY, false)).thenReturn(enabled);

        GetMajorCreditorAccountHeaderSummaryResponse result = majorCreditorService.getHeaderSummary(101L);

        assertEquals(expected, result.getBusinessUnitDetails().getWelshSpeaking());
        assertEquals("12345678", result.getMajorCreditor().getAccountNumber());
        assertEquals(BigInteger.valueOf(8), result.getVersion());
        verify(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            RELEASE_1B_1_1, RELEASE_1B_1_1_ENABLED_PROPERTY, false);
    }

    @Test
    void defendantHeader_notFoundPreservesError() {
        when(defendantAccountHeaderViewRepositoryService.getHeaderViewById(77L))
            .thenThrow(new EntityNotFoundException("Defendant account not found: 77"));

        EntityNotFoundException exception = assertThrows(EntityNotFoundException.class,
            () -> defendantService.getHeaderSummary(77L));

        assertEquals("Defendant account not found: 77", exception.getMessage());
        verifyNoInteractions(featureToggleApi, defendantAccountHeaderSummaryMapper);
    }

    @Test
    void creditorHeader_notFoundPreservesError() {
        when(majorCreditorAccountHeaderRepository.findById(101L)).thenReturn(Optional.empty());

        EntityNotFoundException exception = assertThrows(EntityNotFoundException.class,
            () -> majorCreditorService.getHeaderSummary(101L));

        assertEquals("Major creditor account not found: 101", exception.getMessage());
        verifyNoInteractions(featureToggleApi, majorCreditorAccountHeaderEntityMapper);
    }
}
