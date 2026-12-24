package uk.gov.hmcts.opal.mapper.response;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import tools.jackson.databind.ObjectMapper;
import java.math.BigInteger;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.parallel.Isolated;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import uk.gov.hmcts.opal.dto.legacy.AddressDetailsLegacy;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.dto.legacy.LegacyGetMinorCreditorAccountAtAGlanceResponse.AtAGlanceDefendant;
import uk.gov.hmcts.opal.dto.legacy.common.IndividualDetails;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyPartyDetails;
import uk.gov.hmcts.opal.dto.legacy.common.LegacyPayment;
import uk.gov.hmcts.opal.dto.legacy.common.OrganisationDetails;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.minorcreditor.MinorCreditorAccountAtAGlanceEntity;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAccountAtAGlanceResponse;
import uk.gov.hmcts.opal.generated.model.MinorCreditorAtAGlanceDefendant;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = MinorCreditorAccountAtAGlanceResponseMapperTest.MapperTestConfig.class)
@Isolated
class MinorCreditorAccountAtAGlanceResponseMapperTest {

    @Autowired
    private MinorCreditorAccountAtAGlanceResponseMapper mapper;

    @Test
    void testLegacyToOpalFullConversion() {

        //Arrange
        LegacyPartyDetails legacyParty = LegacyPartyDetails.builder()
            .partyId("theEmpire")
            .organisationFlag(true)
            .organisationDetails(OrganisationDetails.builder().organisationName("The Empire").build())
            .individualDetails(IndividualDetails.builder()
                .title("Emperor")
                .forenames("Sheev")
                .surname("Palpatine")
                .dateOfBirth(LocalDate.of(3000, 12, 25))
                .age("Ageless")
                .nationalInsuranceNumber("66")
                .individualAliases(new IndividualDetails.IndividualAlias[] {
                    IndividualDetails.IndividualAlias.builder()
                        .aliasId("sith")
                        .sequenceNumber((short) 1)
                        .surname("Sidious")
                        .forenames("Darth")
                        .build()})
                .build())
            .build();

        AddressDetailsLegacy legacyAddress = AddressDetailsLegacy.builder()
            .addressLine1("The")
            .addressLine2("Death")
            .addressLine3("Star")
            .addressLine4("2")
            .addressLine5(null)
            .postcode("SP4 C3")
            .build();

        AtAGlanceDefendant defendant = AtAGlanceDefendant.builder()
            .accountNumber("R3B3LS")
            .accountId(66L)
            .organisationFlag(Boolean.TRUE)
            .organisationName("Acme Corporation")
            .build();

        LegacyPayment payment = LegacyPayment.builder()
            .isBacs(true)
            .holdPayment(false)
            .build();

        LegacyGetMinorCreditorAccountAtAGlanceResponse legacyResponse =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .party(legacyParty)
                .address(legacyAddress)
                .creditorAccountId(66L)
                .creditorAccountVersion(BigInteger.valueOf(1))
                .defendant(defendant)
                .payment(payment)
                .errorResponse(null)
                .build();

        //Act
        MinorCreditorAccountAtAGlanceResponse result = mapper.toDto(legacyResponse);

        //Assert
        assertEquals(66L, result.getCreditorAccountId());
        assertEquals(BigInteger.ONE, result.getVersion());
        assertEquals("theEmpire", result.getParty().getPartyId());
        assertEquals("The Empire", result.getParty().getOrganisationDetails().get().getOrganisationName());
        assertEquals("Sheev", result.getParty().getIndividualDetails().get().getForenames().get());
        assertEquals("Sidious", result.getParty().getIndividualDetails().get()
            .getIndividualAliases().get().getFirst().getSurname());
        assertEquals("SP4 C3", result.getAddress().getPostcode().get());
        assertEquals(66L, result.getDefendant().getAccountId().get());
        assertEquals(Boolean.TRUE, result.getDefendant().getOrganisation());
        assertEquals("Acme Corporation", result.getDefendant().getOrganisationName());
        assertTrue(result.getPayment().getIsBacs());
    }

    @Test
    void testLegacyToOpalConversionForIndividualDefendant() {
        AtAGlanceDefendant defendant = AtAGlanceDefendant.builder()
            .accountNumber("IND-1977")
            .accountId(1977L)
            .title("Master")
            .forenames("Luke")
            .surname("Skywalker")
            .organisationFlag(Boolean.FALSE)
            .build();

        LegacyGetMinorCreditorAccountAtAGlanceResponse legacyResponse =
            LegacyGetMinorCreditorAccountAtAGlanceResponse.builder()
                .defendant(defendant)
                .build();

        MinorCreditorAtAGlanceDefendant result = mapper.toDto(legacyResponse).getDefendant();

        assertEquals("IND-1977", result.getAccountNumber().get());
        assertEquals(1977L, result.getAccountId().get());
        assertEquals("Master", result.getTitle().get());
        assertEquals("Luke", result.getForenames().get());
        assertEquals("Skywalker", result.getSurname());
        assertEquals(Boolean.FALSE, result.getOrganisation());
        assertNull(result.getOrganisationName());
    }

    @Test
    void testEntityToOpalCompanyCreditorWithIndividualDefendant() {
        MinorCreditorAccountAtAGlanceEntity entity = MinorCreditorAccountAtAGlanceEntity.builder()
            .creditorId(66L)
            .versionNumber(2L)
            .accountNumber("ORDER-66")
            .addressLine1("Jedi Temple")
            .addressLine2("Galactic City")
            .addressLine3("Coruscant")
            .addressLine4("Core Worlds")
            .addressLine5("Galactic Republic")
            .postcode("C0R U5C")
            .defendantAccountId(1977L)
            .defendantAccountNumber("REB-1977")
            .defendantTitle("Master")
            .defendantForenames("Luke")
            .defendantSurname("Skywalker")
            .payByBacs(Boolean.TRUE)
            .holdPayout(Boolean.FALSE)
            .creditorOrganisation(Boolean.TRUE)
            .organisationName("The Empire")
            .build();

        PartyEntity defendantParty = PartyEntity.builder()
            .organisation(false)
            .build();

        MinorCreditorAccountAtAGlanceResponse dto =
            mapper.toDto(entity, null, defendantParty);

        assertNotNull(dto);

        // creditor account
        assertEquals(66L, dto.getCreditorAccountId());
        assertEquals(BigInteger.valueOf(2), dto.getVersion());

        // address
        assertNotNull(dto.getAddress());
        assertEquals("Jedi Temple", dto.getAddress().getAddressLine1());
        assertEquals("Galactic City", dto.getAddress().getAddressLine2().get());
        assertEquals("Coruscant", dto.getAddress().getAddressLine3().get());
        assertEquals("Core Worlds", dto.getAddress().getAddressLine4().get());
        assertEquals("Galactic Republic", dto.getAddress().getAddressLine5().get());
        assertEquals("C0R U5C", dto.getAddress().getPostcode().get());

        // defendant
        MinorCreditorAtAGlanceDefendant defendant = dto.getDefendant();
        assertNotNull(defendant);
        assertEquals("REB-1977", defendant.getAccountNumber().get());
        assertEquals(1977L, defendant.getAccountId().get());
        assertEquals("Master", defendant.getTitle().get());
        assertEquals("Luke", defendant.getForenames().get());
        assertEquals("Skywalker", defendant.getSurname());
        assertEquals(Boolean.FALSE, defendant.getOrganisation());
        assertNull(defendant.getOrganisationName());

        // payment
        assertNotNull(dto.getPayment());
        assertTrue(dto.getPayment().getIsBacs());
        assertFalse(dto.getPayment().getHoldPayment());
    }

    @Test
    void testEntityToOpalCompanyCreditorWithDifferentCompanyDefendant() {
        MinorCreditorAccountAtAGlanceEntity entity = MinorCreditorAccountAtAGlanceEntity.builder()
            .creditorId(66L)
            .versionNumber(2L)
            .accountNumber("ORDER-66")
            .addressLine1("Jedi Temple")
            .addressLine2("Galactic City")
            .addressLine3("Coruscant")
            .addressLine4("Core Worlds")
            .addressLine5("Galactic Republic")
            .postcode("C0R U5C")
            .payByBacs(Boolean.TRUE)
            .holdPayout(Boolean.FALSE)
            .creditorOrganisation(Boolean.TRUE)
            .organisationName("The Empire")
            .build();

        PartyEntity defendantParty = PartyEntity.builder()
            .organisation(true)
            .organisationName("Rebel Alliance")
            .build();

        MinorCreditorAccountAtAGlanceResponse dto =
            mapper.toDto(entity, null, defendantParty);

        assertNotNull(dto);

        // creditor account
        assertEquals(66L, dto.getCreditorAccountId());
        assertEquals(BigInteger.valueOf(2), dto.getVersion());

        // address
        assertNotNull(dto.getAddress());
        assertEquals("Jedi Temple", dto.getAddress().getAddressLine1());
        assertEquals("Galactic City", dto.getAddress().getAddressLine2().get());
        assertEquals("Coruscant", dto.getAddress().getAddressLine3().get());
        assertEquals("Core Worlds", dto.getAddress().getAddressLine4().get());
        assertEquals("Galactic Republic", dto.getAddress().getAddressLine5().get());
        assertEquals("C0R U5C", dto.getAddress().getPostcode().get());

        // defendant
        MinorCreditorAtAGlanceDefendant defendant = dto.getDefendant();
        assertNotNull(defendant);
        assertNull(defendant.getAccountNumber().get());
        assertNull(defendant.getAccountId().get());
        assertNull(defendant.getTitle().get());
        assertNull(defendant.getForenames().get());
        assertNull(defendant.getSurname());
        assertEquals(Boolean.TRUE, defendant.getOrganisation());
        assertEquals("Rebel Alliance", defendant.getOrganisationName());

        // payment
        assertNotNull(dto.getPayment());
        assertTrue(dto.getPayment().getIsBacs());
        assertFalse(dto.getPayment().getHoldPayment());
    }

    @Configuration
    @ComponentScan(basePackages = "uk.gov.hmcts.opal.mapper")
    static class MapperTestConfig {

        @Bean
        public ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

}
