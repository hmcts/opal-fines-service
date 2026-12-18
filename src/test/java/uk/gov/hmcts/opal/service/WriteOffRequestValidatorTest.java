package uk.gov.hmcts.opal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.validation.Validation;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.exc.InputCoercionException;
import tools.jackson.databind.DatabindException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.exc.InvalidNullException;
import uk.gov.hmcts.opal.dto.WriteOffCommand;
import uk.gov.hmcts.opal.dto.WriteOffCommand.ImpositionAmount;
import uk.gov.hmcts.opal.generated.model.WriteOffImpositionsRequestDefendantAccount;

class WriteOffRequestValidatorTest {

    private static final String VERSION = "\"7\"";
    private static final String FIRST_PAIR = """
        {"imposition_id":72,"write_off_amount":12.50}
        """;
    private static final String SECOND_PAIR = """
        {"imposition_id":11,"write_off_amount":5.25}
        """;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final WriteOffRequestValidator validator = new WriteOffRequestValidator();

    @Test
    void normalisesCaseAndKeepsPartialPairsInRequestOrder() {
        WriteOffCommand command = validator.validate(VERSION, request("PaRtIaL", ", \"impositions\":["
            + FIRST_PAIR + "," + SECOND_PAIR + "]"));

        assertThat(command.expectedVersion()).isEqualTo(7L);
        assertThat(command.category()).isEqualTo("ADMIN");
        assertThat(command.reasonCode()).isEqualTo("OTHERS");
        assertThat(command.details()).isEqualTo("Synthetic write-off");
        assertThat(command.impositions()).containsExactly(
            new ImpositionAmount(72L, new BigDecimal("12.50")),
            new ImpositionAmount(11L, new BigDecimal("5.25")));
    }

    @Test
    void fullWithOmittedImpositionsProducesEmptyPairs() {
        assertThat(validator.validate(VERSION, request("FuLl", "")).impositions()).isEmpty();
    }

    @Test
    void rejectsSuppliedImpositionsForFull() {
        assertBadRequest(VERSION, request("full", ", \"impositions\":[]"));
        assertBadRequest(VERSION, request("full", ", \"impositions\":[" + FIRST_PAIR + "]"));
    }

    @ParameterizedTest
    @ValueSource(strings = {", \"impositions\":null", ", \"impositions\":[null]"})
    void rejectsExplicitNullAtJsonBinding(String payloadTail) {
        assertThatThrownBy(() -> request("full", payloadTail)).isInstanceOf(InvalidNullException.class);
    }

    @Test
    void rejectsSelectionIdOutsideLongRange() {
        assertThatThrownBy(() -> request("partial", """
            , "impositions":[{"imposition_id":9223372036854775808,"write_off_amount":1.00}]
            """)).isInstanceOf(InputCoercionException.class);
    }

    @Test
    void rejectsMisspelledSelectionPropertyOnFullRequest() {
        assertThatThrownBy(() -> request("full", """
            , "imposition":[{}]
            """)).isInstanceOf(DatabindException.class);
    }

    @Test
    void rejectsUnknownPropertyInPartialSelection() {
        assertThatThrownBy(() -> request("partial", """
            , "impositions":[{"imposition_id":72,"write_off_amount":1.00,"unexpected":true}]
            """)).isInstanceOf(DatabindException.class);
    }

    @Test
    void rejectsMissingEmptyOrDuplicatePartialPairs() {
        assertBadRequest(VERSION, request("partial", ""));
        assertBadRequest(VERSION, request("partial", ", \"impositions\":[]"));
        assertBadRequest(VERSION, request("partial", ", \"impositions\":[" + FIRST_PAIR + "," + FIRST_PAIR + "]"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.005,0.005", "1.00,0.005", "0,1.00", "-0.01,1.00"})
    void rejectsAmountsThatAreNotPositiveWholePence(String amounts) {
        String[] pair = amounts.split(",");
        assertBadRequest(VERSION, request("partial", """
            , "impositions":[
                {"imposition_id":72,"write_off_amount":%s},
                {"imposition_id":11,"write_off_amount":%s}
            ]
            """.formatted(pair[0], pair[1])));
    }

    @Test
    void allowsAdditionalTrailingZerosWithoutChangingAmount() {
        WriteOffCommand command = validator.validate(VERSION, request("partial", """
            , "impositions":[{"imposition_id":72,"write_off_amount":1.230}]
            """));

        assertThat(command.impositions()).containsExactly(new ImpositionAmount(72L, new BigDecimal("1.230")));
    }

    @Test
    void rejectsUnrecognisedActionOrCategory() {
        assertBadRequest(VERSION, request("other", ""));
        assertBadRequest(VERSION, request("full", "").category("SYSTEM"));
        assertBadRequest(VERSION, request("full", "").category(null));
    }

    @Test
    void generatedModelValidatesRequiredReasonAndDetailBoundaries() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var modelValidator = factory.getValidator();
            assertThat(modelValidator.validate(request("full", "").writeOffDetails("x".repeat(100)))).isEmpty();
            assertThat(modelValidator.validate(request("full", "").writeOffDetails("x".repeat(101))))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("writeOffDetails");
            assertThat(modelValidator.validate(request("full", "").writeOffDetails(" ").writeOffCodeId(null)))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("writeOffDetails", "writeOffCodeId");
        }
    }

    @Test
    void countsSupplementaryUnicodeAsOneDetailCharacter() {
        String details = "x".repeat(99) + Character.toString(0x1F600);
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var modelValidator = factory.getValidator();
            assertThat(modelValidator.validate(request("full", "").writeOffDetails(details))).isEmpty();
            assertThat(modelValidator.validate(request("full", "").writeOffDetails(details + "x")))
                .extracting(violation -> violation.getPropertyPath().toString())
                .contains("writeOffDetails");
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"\"9\"2", "W/\"7\"", "7,8", "*", "-1", "\"9223372036854775808\""})
    void rejectsMalformedOrOverflowingIfMatch(String version) {
        assertBadRequest(version, request("full", ""));
    }

    private void assertBadRequest(String ifMatch, WriteOffImpositionsRequestDefendantAccount request) {
        assertThatThrownBy(() -> validator.validate(ifMatch, request))
            .isInstanceOfSatisfying(ResponseStatusException.class, error -> {
                assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
                assertThat(error.getCause()).isNull();
            });
    }

    private WriteOffImpositionsRequestDefendantAccount request(String action, String extraProperties) {
        return objectMapper.readValue("""
            {
              "action_type":"%s",
              "category":"aDmIn",
              "write_off_code_id":"OTHERS",
              "write_off_details":"Synthetic write-off"%s
            }
            """.formatted(action, extraProperties), WriteOffImpositionsRequestDefendantAccount.class);
    }
}
