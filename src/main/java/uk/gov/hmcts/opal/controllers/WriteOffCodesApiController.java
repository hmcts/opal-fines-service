package uk.gov.hmcts.opal.controllers;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static uk.gov.hmcts.opal.common.controllers.advice.OpalProblemDetailFactory.createProblemDetail;
import static uk.gov.hmcts.opal.common.controllers.advice.OpalProblemDetailFactory.responseWithProblemDetail;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.Explode;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.enums.ParameterStyle;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import jakarta.validation.ConstraintViolationException;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.generated.http.api.WriteOffCodesApi;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesCategory;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesResponse;
import uk.gov.hmcts.opal.service.opal.OpalWriteOffCodesService;

@RestController
@RequiredArgsConstructor
@Slf4j(topic = "opal.WriteOffCodesApiController")
@SecurityScheme(name = "WriteOffCodesAuthentication", type = SecuritySchemeType.HTTP, scheme = "bearer",
    bearerFormat = "JWT")
public class WriteOffCodesApiController implements WriteOffCodesApi {

    private static final String INVALID_CATEGORY = "Category must contain only ADMIN, JUDICIAL or SYSTEM.";

    private final OpalWriteOffCodesService service;

    @Override
    @GetMapping(path = "/write-off-codes", produces = APPLICATION_JSON_VALUE)
    public ResponseEntity<WriteOffCodesResponse> getWriteOffCodes(
        @Parameter(name = "category", in = ParameterIn.QUERY, style = ParameterStyle.FORM, explode = Explode.FALSE,
            description = "Categories to include as CSV or repeated parameters. "
                + "Omit to return the full catalogue, including System.",
            array = @ArraySchema(minItems = 1, schema = @Schema(implementation = WriteOffCodesCategory.class)))
        @Nullable List<WriteOffCodesCategory> category
    ) {
        if (category != null && (category.isEmpty() || category.stream().anyMatch(Objects::isNull))) {
            throw new ResponseStatusException(BAD_REQUEST, INVALID_CATEGORY);
        }
        return ResponseEntity.ok(service.getWriteOffCodes(category));
    }

    // Common-lib 0.3.42 returns 406 for enum binding failures and has no Jakarta constraint-violation handler.
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, ConstraintViolationException.class})
    ResponseEntity<ProblemDetail> invalidCategory() {
        ProblemDetail problem = createProblemDetail(BAD_REQUEST, BAD_REQUEST.getReasonPhrase(), INVALID_CATEGORY,
            "invalid-write-off-category", false, null, log);
        return responseWithProblemDetail(BAD_REQUEST, problem);
    }
}
