package uk.gov.hmcts.opal.mapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.dto.GetMajorCreditorAccountHeaderSummaryResponse;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorAccountHeaderEntity;
import uk.gov.hmcts.opal.mapper.common.BusinessUnitSummaryMapper;

class MajorCreditorAccountHeaderEntityMapperTest {

    private final BusinessUnitSummaryMapper businessUnitMapper = Mappers.getMapper(BusinessUnitSummaryMapper.class);

    private final MajorCreditorAccountHeaderEntityMapper mapper =
        new MajorCreditorAccountHeaderEntityMapper(businessUnitMapper);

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
