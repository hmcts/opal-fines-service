package uk.gov.hmcts.opal.service.refdata.prosecutor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import tools.jackson.databind.ObjectMapper;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.ProsecutorOpalEntity;
import uk.gov.hmcts.opal.refdata.RefDataHandlerRegistry;
import uk.gov.hmcts.opal.refdata.RefDataMessageDecoder;
import uk.gov.hmcts.opal.refdata.RefDataMessageProcessor;
import uk.gov.hmcts.opal.refdata.RefDataRefDataMessageProcessorImpl;
import uk.gov.hmcts.opal.refdata.RefDataUpdateHandler;
import uk.gov.hmcts.opal.refdata.schemavalidation.JsonSchemaValidationException;
import uk.gov.hmcts.opal.refdata.schemavalidation.SchemaValidationService;
import uk.gov.hmcts.opal.repository.OpalProsecutorRepository;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@SpringBootTest(properties = "opal.ref-data.service-bus.consumer-enabled=false")
@Import(OpalProsecutorMessageProcessingIntegrationTest.TestRefDataConfiguration.class)
@RequiredArgsConstructor
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class OpalProsecutorMessageProcessingIntegrationTest extends AbstractIntegrationTest {

    private static final String VALID_CODE = "091";
    private static final String UPDATE_CODE = "902";
    private static final String ROLLBACK_VALID_CODE = "903";
    private static final String ROLLBACK_INVALID_CODE = "904";
    private static final String ROLLBACK_SECOND_VALID_CODE = "907";
    private static final String DELETE_CODE = "905";
    private static final String CACHE_INVALIDATION_CODE = "906";
    private static final String CACHE_TEST_KEY = "prosecutor-cache-invalidation-test";

    private final RefDataMessageProcessor processor;
    private final OpalProsecutorRepository repository;
    private final OpalProsecutorRefDataHandler handler;
    private final CacheManager cacheManager;

    @TestConfiguration
    static class TestRefDataConfiguration {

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

    @Test
    @JiraStory("PO-11021")
    @JiraEpic("PO-9031")
    @JiraTestKey("PO-11021")
    void processesValidProsecutorMessageUsingProsecutorAddress() {
        try {
            processor.processMessage(OpalProsecutorMessageBuilder.messageWithAddresses(VALID_CODE));

            assertThat(repository.findById(VALID_CODE))
                .get()
                .satisfies(entity -> {
                    assertThat(entity.getProsecutorCode()).isEqualTo(VALID_CODE);
                    assertThat(entity.getName()).isEqualTo("Test Prosecutor");
                    assertThat(entity.getAddressLine1()).isEqualTo("Prosecutor line 1");
                    assertThat(entity.getAddressLine2()).isEqualTo("Prosecutor line 2");
                    assertThat(entity.getAddressLine3()).isEqualTo("Prosecutor line 3");
                    assertThat(entity.getAddressLine4()).isEqualTo("Prosecutor line 4");
                    assertThat(entity.getAddressLine5()).isEqualTo("Prosecutor line 5");
                    assertThat(entity.getPostcode()).isEqualTo("PR1 1AA");
                    assertThat(entity.getEndDate()).isNull();
                });
        } finally {
            repository.deleteById(VALID_CODE);
        }
    }

    @Test
    @JiraStory("PO-11021")
    @JiraEpic("PO-9031")
    @JiraTestKey("PO-11021")
    void updatesExistingProsecutorWithoutUpdatingEndDateAndClearsNullableAddress() {
        LocalDateTime existingEndDate = LocalDateTime.of(2027, 3, 4, 0, 0);
        ProsecutorOpalEntity existing = ProsecutorOpalEntity.builder()
            .prosecutorCode(UPDATE_CODE)
            .name("Existing Prosecutor")
            .addressLine1("Existing address")
            .postcode("PR1 1AA")
            .endDate(existingEndDate)
            .build();
        repository.saveAndFlush(existing);

        try {
            processor.processMessage(OpalProsecutorMessageBuilder.messageWithEndDateAndNoAddresses(
                UPDATE_CODE, "2028-03-04"));

            assertThat(repository.findById(UPDATE_CODE))
                .get()
                .satisfies(entity -> {
                    assertThat(entity.getName()).isEqualTo("Updated Prosecutor");
                    assertThat(entity.getAddressLine1()).isNull();
                    assertThat(entity.getPostcode()).isNull();
                    assertThat(entity.getEndDate()).isEqualTo(existingEndDate);
                });
        } finally {
            repository.deleteById(UPDATE_CODE);
        }
    }

    @Test
    @JiraStory("PO-11021")
    @JiraEpic("PO-9031")
    @JiraTestKey("PO-11021")
    void rejectsProsecutorCodeThatViolatesMessageSchema() {
        String invalidCode = "99715";

        assertThatThrownBy(() -> processor.processMessage(OpalProsecutorMessageBuilder.validMessage(invalidCode)))
            .isInstanceOf(JsonSchemaValidationException.class);

        assertThat(repository.findById(invalidCode)).isEmpty();
    }

    @Test
    @JiraStory("PO-11021")
    @JiraEpic("PO-9031")
    @JiraTestKey("PO-11021")
    void rollsBackAllUpdatesWhenOneProsecutorRecordFails() {
        try {
            assertThatThrownBy(() -> processor.processMessage(
                OpalProsecutorMessageBuilder.messageWithProcessingFailure(
                    ROLLBACK_VALID_CODE, ROLLBACK_INVALID_CODE, ROLLBACK_SECOND_VALID_CODE)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("name must not exceed 200 characters");

            assertThat(repository.findById(ROLLBACK_VALID_CODE)).isEmpty();
            assertThat(repository.findById(ROLLBACK_INVALID_CODE)).isEmpty();
            assertThat(repository.findById(ROLLBACK_SECOND_VALID_CODE)).isEmpty();
        } finally {
            repository.deleteById(ROLLBACK_VALID_CODE);
            repository.deleteById(ROLLBACK_INVALID_CODE);
            repository.deleteById(ROLLBACK_SECOND_VALID_CODE);
        }
    }

    @Test
    @JiraStory("PO-11021")
    @JiraEpic("PO-9031")
    @JiraTestKey("PO-11021")
    void deletesExistingProsecutorUsingBusinessKey() {
        repository.saveAndFlush(ProsecutorOpalEntity.builder()
            .prosecutorCode(DELETE_CODE)
            .name("Prosecutor to delete")
            .build());

        try {
            handler.deleteEntity(DELETE_CODE);

            assertThat(repository.findById(DELETE_CODE)).isEmpty();
        } finally {
            repository.deleteById(DELETE_CODE);
        }
    }

    @Test
    @JiraStory("PO-11021")
    @JiraEpic("PO-9031")
    @JiraTestKey("PO-11021")
    void clearsProsecutorReferenceDataCacheAfterMessageIsProcessed() {
        Cache cache = cacheManager.getCache(handler.cachesToClear().getFirst());
        assertThat(cache).isNotNull();
        cache.put(CACHE_TEST_KEY, "cached value");
        assertThat(cache.get(CACHE_TEST_KEY)).isNotNull();

        try {
            processor.processMessage(OpalProsecutorMessageBuilder.validMessage(CACHE_INVALIDATION_CODE));

            assertThat(cache.get(CACHE_TEST_KEY)).isNull();
        } finally {
            repository.deleteById(CACHE_INVALIDATION_CODE);
            cache.clear();
        }
    }
}
