package uk.gov.hmcts.opal.legacyrolemapping.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringReader;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.legacyrolemapping.dto.ParsedUserMappingDto;

class UserRoleMappingParserServiceTest {

    private final UserRoleMappingParserService parser = new UserRoleMappingParserService();

    @Test
    void skipsRowsWithTheWrongNumberOfColumns() throws IOException {
        var result = parser.parse(new StringReader("""
            email_address,business_unit_id,role_id
            short@example.invalid,65
            first@example.invalid,65,1
            extra@example.invalid,66,2,extra
            first@example.invalid,66,1
            """));

        assertThat(result.validUsers()).containsExactly(
            new ParsedUserMappingDto("first@example.invalid", Map.of("1", Set.of("65", "66"))));
        assertThat(result.invalidEmails()).isEmpty();
    }

    @Test
    void removesNonContiguousUserAndSkipsLaterRowsForThatUser() throws IOException {
        var result = parser.parse(new StringReader("""
            email_address,business_unit_id,role_id
            first@example.invalid,65,1
            second@example.invalid,66,2
            FIRST@example.invalid,67,3
            first@example.invalid,68,4
            third@example.invalid,69,5
            """));

        assertThat(result.invalidEmails()).containsExactly("first@example.invalid");
        assertThat(result.validUsers()).containsExactly(
            new ParsedUserMappingDto("second@example.invalid", Map.of("2", Set.of("66"))),
            new ParsedUserMappingDto("third@example.invalid", Map.of("5", Set.of("69"))));
    }
}
