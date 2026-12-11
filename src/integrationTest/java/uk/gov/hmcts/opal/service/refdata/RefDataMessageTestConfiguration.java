package uk.gov.hmcts.opal.service.refdata;

import java.util.List;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.refdata.RefDataHandlerRegistry;
import uk.gov.hmcts.opal.refdata.RefDataMessageDecoder;
import uk.gov.hmcts.opal.refdata.RefDataMessageProcessor;
import uk.gov.hmcts.opal.refdata.RefDataRefDataMessageProcessorImpl;
import uk.gov.hmcts.opal.refdata.RefDataUpdateHandler;
import uk.gov.hmcts.opal.refdata.schemavalidation.SchemaValidationService;

@TestConfiguration
public class RefDataMessageTestConfiguration {

    @Bean
    RefDataHandlerRegistry refDataHandlerRegistry(List<RefDataUpdateHandler<?, ?>> handlers) {
        return new RefDataHandlerRegistry(handlers);
    }

    @Bean
    SchemaValidationService schemaValidationService() {
        return new SchemaValidationService();
    }

    @Bean
    RefDataMessageDecoder refDataMessageDecoder(ObjectMapper objectMapper,
        SchemaValidationService schemaValidationService, RefDataHandlerRegistry handlerRegistry) {
        return new RefDataMessageDecoder(objectMapper, schemaValidationService, handlerRegistry);
    }

    @Bean
    RefDataMessageProcessor refDataMessageProcessor(CacheManager cacheManager, RefDataMessageDecoder decoder,
        RefDataHandlerRegistry handlerRegistry) {
        return new RefDataRefDataMessageProcessorImpl(cacheManager, decoder, handlerRegistry);
    }
}
