package uk.gov.hmcts.opal.service;

import java.util.Set;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.dto.ToJsonString;

public final class ResultWelshParameters {

    private ResultWelshParameters() {
    }

    private static final String WELSH_PARAMETER_PREFIX = "cy_";
    private static final String WELSH_PARAMETER_HINT = "Provide a welsh version for the defendant";
    private static final Set<String> WELSH_PARAMETER_TYPES = Set.of(
        "text",
        "text-60",
        "text-100",
        "text-1000",
        "date",
        "integer",
        "decimal",
        "menu-radio",
        "menu-checkbox",
        "menu-autocomplete"
    );

    public static String addWelshResultParameters(String resultParameters) {
        try {
            JsonNode parameters = ToJsonString.toJsonNode(resultParameters);
            if (!parameters.isArray()) {
                return resultParameters;
            }

            ArrayNode updatedParameters = ToJsonString.getObjectMapper().createArrayNode();
            for (JsonNode parameter : parameters) {
                updatedParameters.add(parameter.deepCopy());
                if (isWelshParameterRequired(parameter)) {
                    updatedParameters.add(createWelshParameter(parameter));
                }
            }

            return ToJsonString.getObjectMapper().writeValueAsString(updatedParameters);
        } catch (JacksonException e) {
            return resultParameters;
        }
    }

    private static boolean isWelshParameterRequired(JsonNode parameter) {
        return parameter.isObject()
            && WELSH_PARAMETER_TYPES.contains(parameter.path("type").asText())
            && parameter.path("language_dependent").asBoolean(false);
    }

    private static ObjectNode createWelshParameter(JsonNode parameter) {
        ObjectNode welshParameter = (ObjectNode) parameter.deepCopy();
        welshParameter.put("name", WELSH_PARAMETER_PREFIX + parameter.path("name").asText());
        welshParameter.put("hint", WELSH_PARAMETER_HINT);
        return welshParameter;
    }

}
