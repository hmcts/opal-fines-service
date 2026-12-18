package uk.gov.hmcts.opal.service.opal;

import static java.lang.String.format;

import com.networknt.schema.Error;
import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaException;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.path.PathType;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.common.dto.ToJsonString;
import uk.gov.hmcts.opal.exception.JsonSchemaValidationException;
import uk.gov.hmcts.opal.exception.JsonSchemaValidationException.JsonSchemaValidationError;
import uk.gov.hmcts.opal.exception.SchemaConfigurationException;

@Slf4j(topic = "opal.JsonSchemaValidationService")
@Service
public class JsonSchemaValidationService {

    private static final String PATH_ROOT = "jsonSchemas";
    private static final String CLASSPATH_PREFIX = "classpath:";
    private static final SchemaRegistry SCHEMA_REGISTRY = SchemaRegistry.withDefaultDialect(
        SpecificationVersion.DRAFT_2020_12,
        registry -> registry.schemaRegistryConfig(SchemaRegistryConfig.builder().pathType(PathType.LEGACY).build()));

    private static final Map<String, Schema> schemaCache = new ConcurrentHashMap<>();

    public boolean isValid(String body, String jsonSchemaFileName) {
        Set<String> errors = validate(body, jsonSchemaFileName);
        if (!errors.isEmpty()) {
            log.error(":isValid: for JSON schema '{}', found {} validation errors.", jsonSchemaFileName, errors.size());
            for (String msg : errors) {
                log.error(":isValid: error: {}", msg);
            }
            return false;
        }
        return true;
    }

    public boolean isValid(JsonNode jsonNode, String jsonSchemaFileName) {
        Schema jsonSchema = getJsonSchema(jsonSchemaFileName);
        try {
            List<Error> msgs = jsonSchema.validate(jsonNode.toString(), InputFormat.JSON);
            if (!msgs.isEmpty()) {
                log.error(":isValid: for JSON schema '{}', found {} validation errors.", jsonSchemaFileName,
                    msgs.size());
                for (Error msg : msgs) {
                    log.error(":isValid: error: {}", msg);
                }
            }
            return msgs.isEmpty();
        } catch (Exception ex) {
            log.error(":isValid: exception during schema validation", ex);
            return false;
        }
    }

    public void validateOrError(String body, String jsonSchemaFileName) {
        List<Error> validationMessages;
        try {
            validationMessages = validateMessages(body, jsonSchemaFileName);
        } catch (JsonSchemaValidationException jsve) {
            throw new JsonSchemaValidationException(
                formatValidationErrorMessage(jsonSchemaFileName, Set.of(jsve.getMessage()), body),
                jsve
            );
        }
        if (!validationMessages.isEmpty()) {
            Set<String> messages = validationMessages.stream()
                .map(Error::toString)
                .collect(Collectors.toSet());
            throw new JsonSchemaValidationException(
                formatValidationErrorMessage(jsonSchemaFileName, messages, body),
                toValidationErrors(validationMessages)
            );
        }
    }

    public void validateSensitiveRequest(String body, String schemaPath) {
        Schema schema = getJsonSchema(schemaPath);
        try {
            if (!schema.validate(body, InputFormat.JSON).isEmpty()) {
                throw new JsonSchemaValidationException("The request does not conform to the required JSON schema");
            }
        } catch (JacksonException ex) {
            // A parser exception can contain personal data from the request.
            throw new JsonSchemaValidationException("The request contains invalid JSON");
        }
    }

    public Set<String> validate(String body, String jsonSchemaFileName) {
        try {
            return validateMessages(body, jsonSchemaFileName).stream()
                .map(Error::toString)
                .collect(Collectors.toSet());
        } catch (JsonSchemaValidationException jsve) {
            return Set.of(jsve.getMessage());
        }
    }

    private List<Error> validateMessages(String body, String jsonSchemaFileName) {
        Schema jsonSchema = getJsonSchema(jsonSchemaFileName);
        getJsonNodeFromStringContent(body);
        return jsonSchema.validate(body, InputFormat.JSON);
    }

    private Set<JsonSchemaValidationError> toValidationErrors(List<Error> validationMessages) {
        return validationMessages.stream()
            .map(validationMessage -> new JsonSchemaValidationError(
                validationMessage.getKeyword(),
                validationMessage.getProperty(),
                validationMessage.toString()
            ))
            .collect(Collectors.toSet());
    }

    private String formatValidationErrorMessage(String jsonSchemaFileName, Set<String> messages, String body) {
        StringBuilder sb = new StringBuilder(messages.size() >> 7);
        sb.append("Validating against JSON schema '")
            .append(jsonSchemaFileName)
            .append("', found ")
            .append(messages.size())
            .append(" validation errors:");
        for (String msg : messages) {
            sb.append("\n\t").append(msg);
        }
        appendContent(sb, body);
        return sb.toString();
    }

    private JsonNode getJsonNodeFromStringContent(String content) {
        try {
            return ToJsonString.getObjectMapper().readTree(content);
        } catch (JacksonException e) {
            StringBuilder sb = new StringBuilder(e.getMessage().length() + content.length() + 99);
            sb.append(e.getOriginalMessage());
            appendContent(sb, content);
            throw new JsonSchemaValidationException(sb.toString(), e);
        }
    }

    private void appendContent(StringBuilder sb, String content) {
        sb.append("\n\tContent to validate:\n\"\"\"\n")
            .append(content)
            .append("\n\"\"\"");
    }

    private Schema getJsonSchema(String schemaFileName) {
        if (schemaFileName.isBlank()) {
            throw new SchemaConfigurationException("A schema filename is required to validate a JSON document.");
        }

        return schemaCache.computeIfAbsent(schemaFileName, this::loadJsonSchema);
    }

    private Schema loadJsonSchema(String schemaFileName) {
        String resourcePath = schemaFileName.startsWith(CLASSPATH_PREFIX)
            ? schemaFileName.substring(CLASSPATH_PREFIX.length())
            : Path.of(PATH_ROOT, schemaFileName).toString();
        ClassPathResource cpr = new ClassPathResource(resourcePath.split("#", 2)[0]);

        if (!cpr.exists()) {
            throw new SchemaConfigurationException(format("No JSON Schema file found at '%s'", cpr.getPath()));
        }

        try {
            return SCHEMA_REGISTRY.getSchema(SchemaLocation.of(CLASSPATH_PREFIX + resourcePath));
        } catch (SchemaException e) {
            throw new SchemaConfigurationException(
                format("Problem reading JSON Schema from '%s'", resourcePath), e);
        }
    }

}
