package uk.gov.hmcts.opal.legacyrolemapping.dto;

import java.util.List;
import java.util.Set;

public record MappingFileProcessingResultDto(
    List<ParsedUserMappingDto> validUsers,
    Set<String> invalidEmails
) {
}
