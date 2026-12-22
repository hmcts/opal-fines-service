package uk.gov.hmcts.opal.mapper.document;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import uk.gov.hmcts.opal.config.ObjectMapperConfiguration;
import uk.gov.hmcts.opal.documents.model.Address;
import uk.gov.hmcts.opal.documents.model.Defendant;
import uk.gov.hmcts.opal.documents.model.DocumentData;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.testdata.PartyTestData;

class DocumentDefendantMapperTest {

    private final DocumentDefendantMapper mapper = Mappers.getMapper(DocumentDefendantMapper.class);

    @Test
    void mapsIndividualAndAllAddressFields() {
        PartyEntity party = PartyTestData.builder().title("Dr").forenames("Test").surname("Defendant")
            .birthDate(LocalDate.of(1985, 4, 6)).addressLine1("Line 1").addressLine2("Line 2")
            .addressLine3("Line 3").addressLine4("Line 4").addressLine5("Line 5").postcode("TE1 1ST").build();

        assertThat(mapper.toDefendant(party)).isEqualTo(Defendant.builder()
            .organisation(false)
            .name(Defendant.Name.builder().title("Dr").forenames("Test").surname("Defendant").build())
            .address(Address.builder().line1("Line 1").line2("Line 2").line3("Line 3")
                .line4("Line 4").line5("Line 5").postcode("TE1 1ST").build())
            .dateOfBirth(LocalDate.of(1985, 4, 6)).build());
    }

    @Test
    void mapsOrganisationAndPreservesAbsentPersonalFields() {
        Defendant mapped = mapper.toDefendant(PartyEntity.builder()
            .organisation(true).organisationName("Test Organisation").build());

        assertThat(mapped).isEqualTo(Defendant.builder().organisation(true)
            .name(Defendant.Name.builder().organisationName("Test Organisation").build())
            .address(new Address()).build());
    }

    @Test
    void serialisesRequiredPayloadTags() {
        var jsonMapper = new ObjectMapperConfiguration().jacksonObjectMapper();
        Defendant defendant = mapper.toDefendant(PartyTestData.builder().title("Dr").forenames("Test")
            .surname("Defendant").birthDate(LocalDate.of(1985, 4, 6)).build());
        var json = jsonMapper.valueToTree(DocumentData.builder().defendant(defendant).build()).get("defendant");

        assertThat(json).isEqualTo(jsonMapper.readTree("""
            {
              "is_organisation": false,
              "name": {"title": "Dr", "forenames": "Test", "surname": "Defendant", "organisation_name": null},
              "address": {"line1": "Line 1", "line2": "Line 2", "line3": "Line 3",
                          "line4": "Line 4", "line5": "Line 5", "postcode": "TE1 1ST"},
              "date_of_birth": "1985-04-06"
            }
            """));
    }

    @Test
    void returnsNullForMissingParty() {
        assertThat(mapper.toDefendant(null)).isNull();
    }
}
