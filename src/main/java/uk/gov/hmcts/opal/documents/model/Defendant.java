package uk.gov.hmcts.opal.documents.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Defendant {

    @JsonProperty("is_organisation")
    private boolean organisation;

    private Name name;

    private Address address;

    @JsonProperty("date_of_birth")
    private LocalDate dateOfBirth;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Name {

        private String title;

        private String forenames;

        @JsonProperty("surname")
        private String surname;

        @JsonProperty("organisation_name")
        private String organisationName;
    }
}
