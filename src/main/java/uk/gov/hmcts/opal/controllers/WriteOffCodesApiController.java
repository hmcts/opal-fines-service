package uk.gov.hmcts.opal.controllers;

import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF;
import static uk.gov.hmcts.opal.util.FeatureFlags.RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.Explode;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.enums.ParameterStyle;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggle;
import uk.gov.hmcts.opal.generated.http.api.WriteOffCodesApi;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesCategory;
import uk.gov.hmcts.opal.generated.model.WriteOffCodesResponse;
import uk.gov.hmcts.opal.service.opal.OpalWriteOffCodesService;

@RestController
@RequiredArgsConstructor
@SecurityScheme(name = "WriteOffCodesAuthentication", type = SecuritySchemeType.HTTP, scheme = "bearer",
    bearerFormat = "JWT")
public class WriteOffCodesApiController implements WriteOffCodesApi {

    private static final String INVALID_CATEGORY = "Category must contain only ADMIN, JUDICIAL or SYSTEM.";

    private final OpalWriteOffCodesService service;

    @Override
    @FeatureToggle(feature = RELEASE_1C_WRITE_OFF, defaultValueProperty = RELEASE_1C_WRITE_OFF_ENABLED_PROPERTY)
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
}
