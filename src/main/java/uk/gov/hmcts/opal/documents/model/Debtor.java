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
public class Debtor {

    @JsonProperty("is_organisation")
    private boolean isOrganisation;

    private Name name;

    private Address address;

    @JsonProperty("birth_date")
    private LocalDate birthDate;

    @JsonProperty("ni_number")
    private String niNumber;

    private Employer employer;

    @JsonProperty("telephone_home")
    private String telephoneHome;

    @JsonProperty("telephone_business")
    private String telephoneBusiness;

    @JsonProperty("telephone_mobile")
    private String telephoneMobile;

    @JsonProperty("email_1")
    private String email1;

    @JsonProperty("email_2")
    private String email2;

    @JsonProperty("vehicle_make")
    private String vehicleMake;

    @JsonProperty("vehicle_registration")
    private String vehicleRegistration;

    @JsonProperty("alias_name_1")
    private String aliasName1;

    @JsonProperty("alias_name_2")
    private String aliasName2;

    @JsonProperty("alias_name_3")
    private String aliasName3;

    @JsonProperty("alias_name_4")
    private String aliasName4;

    @JsonProperty("alias_name_5")
    private String aliasName5;

    private Defendant defendant;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Name {

        private String title;

        private String forenames;

        private String surname;

        @JsonProperty("organisation_name")
        private String organisationName;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Employer {

        private String name;

        private Address address;

        @JsonProperty("employee_number")
        private String employeeNumber;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Defendant {

        private DefendantName name;

        @JsonProperty("organisation_name")
        private String organisationName;

        @JsonProperty("is_debtor")
        private boolean isDebtor;

        @JsonProperty("birth_date")
        private LocalDate birthDate;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class DefendantName {

        private String title;

        private String forenames;

        @JsonProperty("surename")
        private String surname;
    }
}
