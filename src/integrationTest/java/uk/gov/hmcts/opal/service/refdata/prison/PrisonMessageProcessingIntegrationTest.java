package uk.gov.hmcts.opal.service.refdata.prison;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.PrisonEntity;
import uk.gov.hmcts.opal.refdata.RefDataHandlerRegistry;
import uk.gov.hmcts.opal.refdata.RefDataMessageDecoder;
import uk.gov.hmcts.opal.refdata.RefDataMessageProcessor;
import uk.gov.hmcts.opal.refdata.RefDataRefDataMessageProcessorImpl;
import uk.gov.hmcts.opal.refdata.RefDataUpdateHandler;
import uk.gov.hmcts.opal.refdata.schemavalidation.SchemaValidationService;
import uk.gov.hmcts.opal.repository.PrisonRepository;
import uk.gov.hmcts.opal.service.opal.PrisonService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@SpringBootTest(properties = "opal.ref-data.service-bus.consumer-enabled=false")
@Import(PrisonMessageProcessingIntegrationTest.TestRefDataConfiguration.class)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
@JiraStory("PO-11022")
@JiraEpic("PO-10769")
class PrisonMessageProcessingIntegrationTest extends AbstractIntegrationTest {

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
        RefDataMessageDecoder refDataMessageDecoder(
            tools.jackson.databind.ObjectMapper objectMapper,
            SchemaValidationService schemaValidationService,
            RefDataHandlerRegistry handlerRegistry) {
            return new RefDataMessageDecoder(objectMapper, schemaValidationService, handlerRegistry);
        }

        @Bean
        RefDataMessageProcessor refDataMessageProcessor(
            CacheManager cacheManager,
            RefDataMessageDecoder decoder,
            RefDataHandlerRegistry handlerRegistry) {
            return new RefDataRefDataMessageProcessorImpl(cacheManager, decoder, handlerRegistry);
        }
    }

    private final RefDataMessageProcessor processor;
    private final PrisonRepository repository;
    private final PrisonRefDataHandler handler;
    private final PrisonService prisonService;
    private final CacheManager cacheManager;

    PrisonMessageProcessingIntegrationTest(
        RefDataMessageProcessor processor,
        PrisonRepository repository,
        PrisonRefDataHandler handler,
        PrisonService prisonService,
        CacheManager cacheManager) {
        this.processor = processor;
        this.repository = repository;
        this.handler = handler;
        this.prisonService = prisonService;
        this.cacheManager = cacheManager;
    }

    @Test
    @JiraStory("PO-11022")
    @JiraEpic("PO-10769")
    void processesValidPrisonMessage() {
        List<String> names = List.of("First Published Prison", "Second Published Prison");
        try {
            processor.processMessage(PrisonMessageBuilder.messageWithFullAddresses(names, "Initial", "PR1 1AA"));

            names.forEach(name -> assertPersistedAddress(name, "Initial", "PR1 1AA"));
        } finally {
            deletePrisons(names);
        }
    }

    @Test
    @JiraStory("PO-11022")
    @JiraEpic("PO-10769")
    void usesFirstPrisAddressWhenItIsNotTheFirstAddress() {
        // Given
        String name = "Address Selection Prison";

        // When
        processor.processMessage(PrisonMessageBuilder.messageWithAddresses(name));

        // Then
        try {
            assertThat(repository.findByName(name))
                .get()
                .extracting(PrisonEntity::getAddressLine1)
                .isEqualTo("Prison line 1");
        } finally {
            repository.findByName(name).ifPresent(repository::delete);
        }
    }

    @Test
    @JiraStory("PO-11022")
    @JiraEpic("PO-10769")
    void updatesExistingPrison() {
        String name = "Existing Prison";
        try {
            PrisonEntity original = repository.saveAndFlush(PrisonEntity.builder().name(name)
                .addressLine1("Old line 1").addressLine2("Old line 2").addressLine3("Old line 3")
                .addressLine4("Old line 4").addressLine5("Old line 5").postcode("PR1 1AA").build());

            processor.processMessage(PrisonMessageBuilder.messageWithFullAddresses(
                List.of(name), "Updated", "PR4 4DD"));

            assertThat(assertPersistedAddress(name, "Updated", "PR4 4DD")).isEqualTo(original.getPrisonId());
        } finally {
            deletePrisons(List.of(name));
        }
    }

    @Test
    @JiraStory("PO-11091")
    @JiraEpic("PO-10769")
    void clearsOptionalAddressLinesWithExplicitNulls() {
        assertOptionalAddressClearing("Explicit Null Prison", false);
    }

    @Test
    @JiraStory("PO-11091")
    @JiraEpic("PO-10769")
    void clearsOptionalAddressLinesWhenOmitted() {
        assertOptionalAddressClearing("Omitted Address Prison", true);
    }

    @Test
    @JiraStory("PO-11091")
    @JiraEpic("PO-10769")
    void republishesTwoPrisonsWithoutChangingIdsOrCreatingDuplicates() {
        List<String> names = List.of("First Republished Prison", "Second Republished Prison");
        try {
            processor.processMessage(PrisonMessageBuilder.messageWithFullAddresses(names, "Initial", "PR1 1AA"));
            List<Long> originalIds = names.stream()
                .map(name -> assertPersistedAddress(name, "Initial", "PR1 1AA")).toList();

            processor.processMessage(PrisonMessageBuilder.messageWithFullAddresses(names, "Republished", "PR2 2BB"));

            assertThat(names.stream().map(name -> assertPersistedAddress(name, "Republished", "PR2 2BB")).toList())
                .containsExactlyElementsOf(originalIds);
        } finally {
            deletePrisons(names);
        }
    }

    private void assertOptionalAddressClearing(String name, boolean omit) {
        try {
            processor.processMessage(PrisonMessageBuilder.messageWithFullAddresses(
                List.of(name), "Initial", "PR1 1AA"));
            Long originalId = assertPersistedAddress(name, "Initial", "PR1 1AA");

            processor.processMessage(PrisonMessageBuilder.messageClearingOptionalAddressLines(name, omit));

            var row = persistedRow(name);
            assertThat(row).containsEntry("prison_id", originalId).containsEntry("name", name)
                .containsEntry("address_line_1", "Cleared line 1").containsEntry("postcode", "PR2 2BB");
            for (int line = 2; line <= 5; line++) {
                assertThat(row).containsEntry("address_line_" + line, null);
            }
        } finally {
            deletePrisons(List.of(name));
        }
    }

    private Long assertPersistedAddress(String name, String marker, String postcode) {
        var row = persistedRow(name);
        assertThat(row).containsEntry("name", name).containsEntry("postcode", postcode);
        for (int line = 1; line <= 5; line++) {
            assertThat(row).containsEntry("address_line_" + line, marker + " line " + line);
        }
        return (Long) row.get("prison_id");
    }

    private Map<String, Object> persistedRow(String name) {
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM prisons WHERE name = ?", Long.class, name))
            .as("Exactly one persisted prison named %s", name).isEqualTo(1L);
        return jdbcTemplate.queryForMap("SELECT * FROM prisons WHERE name = ?", name);
    }

    private void deletePrisons(List<String> names) {
        names.forEach(name -> repository.findByName(name).ifPresent(repository::delete));
    }

    @Test
    @JiraStory("PO-11022")
    @JiraEpic("PO-10769")
    void rollsBackAllUpdatesWhenRecordProcessingFails() {
        // Given
        String validName = "First Prison";
        String invalidName = "A".repeat(201);

        // When / Then
        assertThatThrownBy(() -> processor.processMessage(
            PrisonMessageBuilder.messageWithProcessingFailure(validName, invalidName)))
            .isInstanceOf(RuntimeException.class);

        // Then
        assertThat(repository.findByName(validName)).isEmpty();
        assertThat(repository.findByName(invalidName)).isEmpty();
    }

    @Test
    @JiraStory("PO-11022")
    @JiraEpic("PO-10769")
    @Transactional
    void deletesPrisonUsingBusinessKey() {
        // Given
        String name = "Delete Prison";
        repository.saveAndFlush(PrisonEntity.builder().name(name).build());

        // When
        handler.deleteEntity(name);

        // Then
        assertThat(repository.findByName(name)).isEmpty();
    }

    @Test
    @JiraStory("PO-11022")
    @JiraEpic("PO-10769")
    void processingMessageClearsPrisonReferenceDataCache() {
        String name = "Cache Eviction Prison";
        cacheManager.getCache("prisonReferenceDataCache").clear();
        try {
            assertThat(prisonService.getPrisonsRefData().getPrisons())
                .noneMatch(prison -> name.equals(prison.getName()));
            repository.saveAndFlush(PrisonEntity.builder().name(name).build());
            assertThat(prisonService.getPrisonsRefData().getPrisons())
                .noneMatch(prison -> name.equals(prison.getName()));

            processor.processMessage(PrisonMessageBuilder.message(name, "PRIS", "Updated line", "PR4 4DD"));

            assertThat(repository.findByName(name)).get()
                .extracting(PrisonEntity::getAddressLine1).isEqualTo("Updated line");
            assertThat(prisonService.getPrisonsRefData().getPrisons())
                .anyMatch(prison -> name.equals(prison.getName()));
        } finally {
            repository.findByName(name).ifPresent(repository::delete);
            cacheManager.getCache("prisonReferenceDataCache").clear();
        }
    }
}
