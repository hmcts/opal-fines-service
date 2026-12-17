package uk.gov.hmcts.opal.config;

import static tools.jackson.databind.cfg.DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS;

import com.fasterxml.jackson.annotation.JsonDeserializeAs;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.PropertyNamingStrategies;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.logging.integration.dto.IdentifierType;

@Configuration
public class ObjectMapperConfiguration {

    @Bean
    @ConditionalOnMissingBean(ObjectMapper.class)
    public ObjectMapper jacksonObjectMapper() {
        return JsonMapper.builder()
            .findAndAddModules()
            .disable(WRITE_DATES_AS_TIMESTAMPS)
            .build();
    }

    @Bean(name = "snakeCaseObjectMapper")
    public ObjectMapper snakeCaseObjectMapper() {
        return JsonMapper.builder()
            .findAndAddModules()
            .disable(WRITE_DATES_AS_TIMESTAMPS)
            .propertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE)
            .build();
    }

    @Bean
    public JsonMapperBuilderCustomizer identifierTypeMixinCustomiser() {
        return builder ->
            builder.addMixIn(IdentifierType.class, IdentiferTypeMixin.class);
    }

    @JsonDeserializeAs(PdplIdentifierType.class)
    abstract static class IdentiferTypeMixin {
    }
}
