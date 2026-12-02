package uk.gov.hmcts.opal.documents.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.HashSet;
import java.util.Set;


//Common abbreviation to avoid excessive verbosity in the codebase.
//PDPL = Personal Data Processing Log
@SuppressWarnings("AbbreviationAsWordInName")
public class PDPLInformation {

    @JsonProperty("defendant_accounts_ids")
    private Set<Long> defendantAccountsIds = new HashSet<>();

    @JsonProperty("parent_guardian_party_ids")
    private Set<Long> parentGuardianPartyIds = new HashSet<>();

    @JsonProperty("minor_creditor_ids")
    private Set<Long> minorCreditorIds = new HashSet<>();

    public void addDefendantAccountId(Long id) {
        defendantAccountsIds.add(id);
    }

    public void addParentGuardianPartyId(Long id) {
        parentGuardianPartyIds.add(id);
    }

    public void addMinorCreditorId(Long id) {
        minorCreditorIds.add(id);
    }
}
