package uk.gov.hmcts.opal.service.refdata.prison;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.TestContainerConfig;
import uk.gov.hmcts.opal.entity.PrisonEntity;
import uk.gov.hmcts.opal.refdata.RefDataHandlerRegistry;
import uk.gov.hmcts.opal.refdata.RefDataMessageDecoder;
import uk.gov.hmcts.opal.refdata.RefDataMessageProcessor;
import uk.gov.hmcts.opal.refdata.RefDataRefDataMessageProcessorImpl;
import uk.gov.hmcts.opal.refdata.RefDataUpdateHandler;
import uk.gov.hmcts.opal.refdata.schemavalidation.JsonSchemaValidationException;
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
    private final SchemaValidationService schemaValidationService;

    PrisonMessageProcessingIntegrationTest(
        RefDataMessageProcessor processor,
        PrisonRepository repository,
        PrisonRefDataHandler handler,
        PrisonService prisonService,
        CacheManager cacheManager,
        SchemaValidationService schemaValidationService) {
        this.processor = processor;
        this.repository = repository;
        this.handler = handler;
        this.prisonService = prisonService;
        this.cacheManager = cacheManager;
        this.schemaValidationService = schemaValidationService;
    }

    @Test
    @JiraStory("PO-11022")
    @JiraEpic("PO-10769")
    void processesValidPrisonMessage() {
        // Given
        String name = "Processed Prison";

        // When
        processor.processMessage(PrisonMessageBuilder.message(name, "PRIS", "Prison line 1", "PR1 1AA"));

        // Then
        try {
            assertThat(repository.findByName(name))
                .get()
                .satisfies(entity -> {
                    assertThat(entity.getName()).isEqualTo(name);
                    assertThat(entity.getAddressLine1()).isEqualTo("Prison line 1");
                    assertThat(entity.getPostcode()).isEqualTo("PR1 1AA");
                });
        } finally {
            repository.findByName(name).ifPresent(repository::delete);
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
        // Given
        String name = "Existing Prison";
        repository.saveAndFlush(PrisonEntity.builder().name(name).addressLine1("Old line").build());

        // When
        processor.processMessage(PrisonMessageBuilder.message(name, "PRIS", "Updated line", "PR4 4DD"));

        // Then
        try {
            assertThat(repository.findByName(name))
                .get()
                .satisfies(entity -> {
                    assertThat(entity.getAddressLine1()).isEqualTo("Updated line");
                    assertThat(entity.getPostcode()).isEqualTo("PR4 4DD");
                });
        } finally {
            repository.findByName(name).ifPresent(repository::delete);
        }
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

    @Test
    @JiraStory("PO-11091")
    @JiraEpic("PO-10769")
    void replaysOriginalMessageWithoutDuplicates() throws SQLException {
        verifyIsolatedProcessing();
        String name = "Replay Prison " + UUID.randomUUID();
        String message = PrisonMessageBuilder.message(name, "PRIS", "Test prison line", "PR1 1AA");
        try {
            processor.processMessage(message);
            final PrisonSnapshot original = snapshot(name);

            processor.processMessage(message);

            assertUnchangedSinglePrison(name, original);
        } finally {
            deletePrisons(name);
        }
    }

    @Test
    @JiraStory("PO-11091")
    @JiraEpic("PO-10769")
    void sameRecordInNewMessageDoesNotDuplicate() throws SQLException {
        verifyIsolatedProcessing();
        String name = "New Message Prison " + UUID.randomUUID();
        String originalMessage = PrisonMessageBuilder.message(name, "PRIS", "Test prison line", "PR1 1AA");
        String newMessage = PrisonMessageBuilder.message(name, "PRIS", "Test prison line", "PR1 1AA");
        JsonNode originalNode = objectMapper.readTree(originalMessage);
        JsonNode newNode = objectMapper.readTree(newMessage);
        assertThat(newNode.at("/header/message_id")).isNotEqualTo(originalNode.at("/header/message_id"));
        assertThat(newNode.at("/payload/records")).isEqualTo(originalNode.at("/payload/records"));
        try {
            processor.processMessage(originalMessage);
            final PrisonSnapshot original = snapshot(name);

            processor.processMessage(newMessage);

            assertUnchangedSinglePrison(name, original);
        } finally {
            deletePrisons(name);
        }
    }

    @Test
    @JiraStory("PO-11091")
    @JiraEpic("PO-10769")
    void schemaRejectedUpdateLeavesBaselineUnchanged() throws SQLException {
        verifyIsolatedProcessing();
        String name = "Schema Rejection Prison " + UUID.randomUUID();
        try {
            repository.saveAndFlush(baseline(name));
            final PrisonSnapshot original = snapshot(name);
            String message = PrisonMessageBuilder.message(name, "PRIS", "L".repeat(36), "PR1 1AA");

            assertThatThrownBy(() -> processor.processMessage(message))
                .isInstanceOf(JsonSchemaValidationException.class);

            assertUnchangedSinglePrison(name, original);
        } finally {
            deletePrisons(name);
        }
    }

    @Test
    @JiraStory("PO-11091")
    @JiraEpic("PO-10769")
    void rollsBackUpdateAndInsertWhenLaterRecordFails() throws SQLException {
        verifyIsolatedProcessing();
        String existingName = "Rollback Existing Prison " + UUID.randomUUID();
        String newName = "Rollback New Prison " + UUID.randomUUID();
        String invalidName = "X".repeat(201);
        try {
            repository.saveAndFlush(baseline(existingName));
            final PrisonSnapshot original = snapshot(existingName);
            assertThat(repository.findByName(newName)).isEmpty();
            assertThat(repository.findByName(invalidName)).isEmpty();
            String message = PrisonMessageBuilder.messageWithUpdateInsertAndFailure(existingName, newName);
            schemaValidationService.validateOrError(objectMapper.readTree(message), "ref-data/ref_data_schema.json");

            assertThatThrownBy(() -> processor.processMessage(message))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("name");

            assertUnchangedSinglePrison(existingName, original);
            assertThat(repository.findByName(newName)).isEmpty();
            assertThat(repository.findByName(invalidName)).isEmpty();
        } finally {
            deletePrisons(existingName, newName, invalidName);
        }
    }

    private void verifyIsolatedProcessing() throws SQLException {
        try (Connection connection = Objects.requireNonNull(jdbcTemplate.getDataSource()).getConnection()) {
            assertThat(connection.getMetaData().getURL().equals(TestContainerConfig.POSTGRES_CONTAINER.getJdbcUrl()))
                .as("Datasource is the isolated Testcontainers PostgreSQL database")
                .isTrue();
        }
        assertThat(AopUtils.isAopProxy(processor)).as("Processor uses the real transactional Spring proxy").isTrue();
        assertThat(TransactionSynchronizationManager.isActualTransactionActive())
            .as("Processor owns its transaction without an outer test transaction")
            .isFalse();
    }

    private PrisonEntity baseline(String name) {
        return PrisonEntity.builder()
            .name(name)
            .addressLine1("Original line")
            .addressLine2("Original line 2")
            .addressLine3("Original line 3")
            .addressLine4("Original line 4")
            .addressLine5("Original line 5")
            .postcode("PR1 1AA")
            .build();
    }

    private PrisonSnapshot snapshot(String name) {
        PrisonEntity entity = repository.findByName(name).orElseThrow();
        return new PrisonSnapshot(entity.getPrisonId(), entity.getName(), entity.getAddressLine1(),
            entity.getAddressLine2(), entity.getAddressLine3(), entity.getAddressLine4(), entity.getAddressLine5(),
            entity.getPostcode());
    }

    private void assertUnchangedSinglePrison(String name, PrisonSnapshot original) {
        assertThat(snapshot(name)).isEqualTo(original);
        assertThat(repository.findAll()).filteredOn(row -> name.equals(row.getName())).hasSize(1);
    }

    private void deletePrisons(String... names) {
        for (String name : names) {
            repository.findByName(name).ifPresent(repository::delete);
        }
    }

    private record PrisonSnapshot(Long prisonId, String name, String addressLine1, String addressLine2,
                                  String addressLine3, String addressLine4, String addressLine5, String postcode) {
    }
}
