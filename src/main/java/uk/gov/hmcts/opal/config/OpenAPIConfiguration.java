package uk.gov.hmcts.opal.config;

import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

@Configuration
public class OpenAPIConfiguration {

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
            .info(new Info().title("Opal Fines Service")
                      .description("Opal Fines Service")
                      .version("v0.0.1")
                      .license(new License().name("MIT").url("https://opensource.org/licenses/MIT")))
            .externalDocs(new ExternalDocumentation()
                              .description("README")
                              .url("https://github.com/hmcts/opal-fines-service"));
    }

    @Bean
    public OpenApiCustomizer roleMappingResponseMediaTypes() {
        return spec -> {
            PathItem upload = spec.getPaths() == null ? null : spec.getPaths().get("/users/role-mapping/upload");
            if (upload == null || upload.getPost() == null) {
                return;
            }
            // The generated interface repeats all operation media types on each status.
            upload.getPost().getResponses().forEach((status, response) -> {
                if (response.getContent() != null) {
                    String mediaType = "200".equals(status)
                        ? MediaType.APPLICATION_JSON_VALUE : MediaType.APPLICATION_PROBLEM_JSON_VALUE;
                    response.getContent().keySet().retainAll(Set.of(mediaType));
                }
            });
        };
    }

}
