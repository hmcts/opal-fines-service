package uk.gov.hmcts.opal.legacyrolemapping.dto;

import java.util.Map;
import java.util.Set;

public record ParsedUserMappingDto(
    String emailAddress,
    Map<String, Set<String>> roleToBusinessUnits
) {
}
