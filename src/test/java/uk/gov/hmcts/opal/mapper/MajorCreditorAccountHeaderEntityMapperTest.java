package uk.gov.hmcts.opal.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.opal.dto.GetMajorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorAccountHeaderEntity;

class MajorCreditorAccountHeaderEntityMapperTest extends AbstractMapperTest {

    @Autowired
    private MajorCreditorAccountHeaderEntityMapper mapper;

    @ParameterizedTest
    @CsvSource(value = {
        "MJ, true, true, Y", "MJ, true, false, N", "MJ, true, null, N",
        "MJ, false, true, N", "MJ, false, false, N", "MJ, false, null, N",
        "CF, true, true, Y", "CF, true, false, N", "CF, true, null, N",
        "CF, false, true, N", "CF, false, false, N", "CF, false, null, N"
    }, nullValues = "null")
    void toResponse_mapsWelshSpeaking(CreditorAccountType type, boolean enabled,
                                     Boolean welshLanguage, String expected) {

        MajorCreditorAccountHeaderEntity entity = MajorCreditorAccountHeaderEntity.builder()
            .creditorAccountId(101L)
            .creditorAccountNumber("12345678")
            .creditorAccountType(type)
            .versionNumber(8L)
            .businessUnitId((short) 77)
            .businessUnitName("Camberwell Green")
            .businessUnitCode("CBG")
            .welshLanguage(welshLanguage)
            .name("Test creditor")
            .awaitingPayout(new BigDecimal("12.34"))
            .build();

        GetMajorCreditorAccountHeaderSummaryResponse result = mapper.toResponse(entity, enabled);

        assertEquals(expected, result.getBusinessUnitDetails().getWelshSpeaking());
        assertEquals((short) 77, result.getBusinessUnitDetails().getBusinessUnitId());
        assertEquals("Camberwell Green", result.getBusinessUnitDetails().getBusinessUnitName());
        assertEquals("CBG", result.getBusinessUnitDetails().getBusinessUnitCode());
        assertEquals(101L, result.getMajorCreditor().getCreditorAccountId());
        assertEquals("12345678", result.getMajorCreditor().getAccountNumber());
        assertEquals(type.name(), result.getMajorCreditor().getAccountReference().getCreditorAccountType().getValue());
        assertEquals("Test creditor", result.getMajorCreditor().getName());
        assertEquals(BigInteger.valueOf(8), result.getVersion());
        assertEquals(new BigDecimal("12.34"), result.getAwaitingPayout());
    }

    @Test
    void toResponse_mapsBusinessUnitCode() {
        MajorCreditorAccountHeaderEntity entity = MajorCreditorAccountHeaderEntity.builder()
            .creditorAccountId(101L)
            .creditorAccountNumber("12345678")
            .creditorAccountType(CreditorAccountType.MJ)
            .versionNumber(8L)
            .businessUnitId((short) 77)
            .businessUnitName("Camberwell Green")
            .businessUnitCode("CBG")
            .name("Major Creditor Ltd")
            .awaitingPayout(new BigDecimal("12.34"))
            .build();

        GetMajorCreditorAccountHeaderSummaryResponse response = mapper.toResponse(entity, false);

        assertNotNull(response);
        assertEquals(BigInteger.valueOf(8L), response.getVersion());
        assertEquals((short) 77, response.getBusinessUnitDetails().getBusinessUnitId());
        assertEquals("Camberwell Green", response.getBusinessUnitDetails().getBusinessUnitName());
        assertEquals("CBG", response.getBusinessUnitDetails().getBusinessUnitCode());
        assertEquals("N", response.getBusinessUnitDetails().getWelshSpeaking());
        assertEquals(new BigDecimal("12.34"), response.getAwaitingPayout());
    }
}
