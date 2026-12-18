package uk.gov.hmcts.opal.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doReturn;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.azure.storage.blob.BlobServiceClient;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.ReportEntity;
import uk.gov.hmcts.opal.entity.ReportInstanceEntity;
import uk.gov.hmcts.opal.entity.report.ReportInstanceGenerationStatus;
import uk.gov.hmcts.opal.exception.ReportGenerationException;
import uk.gov.hmcts.opal.generated.model.CreateReportInstanceRequestReports;
import uk.gov.hmcts.opal.generated.model.CreateReportInstanceResponseReports;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.gov.hmcts.opal.repository.ReportInstanceRepository;
import uk.gov.hmcts.opal.repository.ReportRepository;
import uk.gov.hmcts.opal.service.report.FileType;
import uk.gov.hmcts.opal.service.report.GenericReportService;
import uk.gov.hmcts.opal.service.report.ReportDataInterface;
import uk.gov.hmcts.opal.service.report.ReportError;
import uk.gov.hmcts.opal.service.report.ReportId;
import uk.gov.hmcts.opal.service.report.ReportInterface;
import uk.gov.hmcts.opal.service.report.ReportMetaData;
import uk.gov.hmcts.opal.service.report.ReportRegistry;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@Transactional
@DirtiesContext
@Import(GenericReportServiceTest.TestBeans.class)
class GenericReportServiceTest extends AbstractIntegrationTest implements Release1CEnabled {

    @Autowired
    private GenericReportService service;

    @Autowired
    private ReportInstanceRepository reportInstanceRepository;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private BlobServiceClient blobServiceClient;

    @Value("${opal.report.storage.container}")
    private String reportContainerName;

    @PersistenceContext
    private EntityManager entityManager;

    static class TestBeans {

        @Bean
        @Primary
        ReportRegistry reportRegistry(ReportInterface<TestReportData> reportTemplate) {
            return new ReportRegistry(List.of(reportTemplate));
        }

        @Bean
        @Primary
        ReportInterface<TestReportData> reportTemplate() {
            return new TestReportTemplate();
        }
    }

    @BeforeEach
    void setUp() {
        Instant fixedInstant = Instant.parse("2026-04-07T10:15:30Z");
        when(clock.instant()).thenReturn(fixedInstant);
        when(clock.getZone()).thenReturn(ZoneOffset.UTC);
        blobServiceClient.getBlobContainerClient(reportContainerName).createIfNotExists();
    }

    @Test
    @JiraStory("PO-2257")
    @JiraEpic("PO-2627")
    @JiraTestKey("PO-6319")
    void generateReportInstanceContent_persistsReadyInstance_happyPath() {
        //Arrange
        UUID location = UUID.randomUUID();
        ReportEntity report = reportRepository.save(buildReportEntity("fp_register"));
        ReportInstanceEntity instance = reportInstanceRepository.save(buildReportInstanceEntity(report));
        doReturn(location).when(blobStore).storeReport(any(InputStream.class));

        //Act
        service.generateReportInstanceContent(instance.getReportInstanceId());

        //Assert
        ReportInstanceEntity saved = reportInstanceRepository.findById(instance.getReportInstanceId()).orElseThrow();
        assertThat(saved.getGenerationStatus()).isEqualTo(ReportInstanceGenerationStatus.READY);
        assertThat(saved.getLocation()).isEqualTo(location);
        assertThat(saved.getCreatedTimestamp())
            .isEqualTo(LocalDateTime.of(2026, 4, 7, 10, 15, 30));
        assertThat(saved.getScheduledDeletionTimestamp())
            .isEqualTo(LocalDateTime.of(2026, 4, 8, 10, 15, 30));
        assertThat(saved.getNoOfRecords()).isEqualTo((short) 42);
        assertThat(saved.getTemplateName()).isEqualTo("test-template-name.doc");
        assertThat(saved.getErrors()).isNull();
    }

    @Test
    @JiraStory("PO-2257")
    @JiraEpic("PO-2627")
    void addReportInstance_createsReportInstanceSuccessfully() {

        ReportEntity report = reportRepository.save(buildReportEntity("fp_register"));

        CreateReportInstanceRequestReports request =
            new CreateReportInstanceRequestReports();

        request.setReportId(report.getReportId());
        request.setBusinessUnitIds(List.of((short) 1));
        request.setReportName("Test Report");

        CreateReportInstanceResponseReports response =
            service.addReportInstance(request, 123L, "Test User", false);

        ReportInstanceEntity saved =
            reportInstanceRepository.findById(response.getReportInstanceId())
                .orElseThrow();

        assertThat(saved.getReport()).isEqualTo(report);
        assertThat(saved.getBusinessUnit()).containsExactly((short) 1);
        assertThat(saved.getRequestedBy()).isEqualTo(123L);
        assertThat(saved.getRequestedByName()).isEqualTo("Test User");
        assertThat(saved.getTemplateName()).isEqualTo("test-template-name.doc");
        assertThat(saved.getReportName()).isEqualTo("Test Report");
        assertThat(saved.getGenerationStatus())
            .isEqualTo(ReportInstanceGenerationStatus.READY);
    }


    @Test
    @JiraStory("PO-2257")
    @JiraEpic("PO-2627")
    @JiraTestKey("PO-6320")
    void generateReportInstanceContent_replacesStoredErrorWhenUploadFails() {
        //Arrange
        ReportEntity report = reportRepository.findById("fp_register").orElseThrow();
        Long instanceId = reportInstanceRepository.saveAndFlush(buildReportInstanceEntity(report))
            .getReportInstanceId();
        entityManager.clear();
        doThrow(new IllegalStateException("Blob store unavailable")).when(blobStore)
            .storeReport(any(InputStream.class));

        //Act
        assertThrows(ReportGenerationException.class,
            () -> service.generateReportInstanceContent(instanceId));

        //Assert
        entityManager.flush();
        entityManager.clear();
        ReportInstanceEntity saved = reportInstanceRepository.findById(instanceId).orElseThrow();
        assertThat(saved.getGenerationStatus()).isEqualTo(ReportInstanceGenerationStatus.ERROR);
        assertThat(saved.getErrors()).extracting(ReportError::error)
            .isEqualTo("java.lang.IllegalStateException: Blob store unavailable");
    }

    private ReportEntity buildReportEntity(String id) {
        ReportEntity report = new ReportEntity();
        report.setReportId(id);
        report.setRetentionPeriod(Duration.ofDays(1));
        report.setTemplateName("test-template-name.doc");
        return report;
    }

    private ReportInstanceEntity buildReportInstanceEntity(ReportEntity report) {
        ReportInstanceEntity instance = new ReportInstanceEntity();
        instance.setReport(report);
        instance.setTemplateName(report.getTemplateName());
        instance.setRequestedBy(123L);
        instance.setRequestedByName("Test User");
        instance.setRequestedAt(LocalDateTime.of(2026, 4, 7, 10, 15, 30));
        instance.setErrors(new ReportError("Error", "Existing error"));
        instance.setGenerationStatus(ReportInstanceGenerationStatus.ERROR);

        return instance;
    }


    private static class TestReportTemplate implements ReportInterface<TestReportData> {

        @Override
        public ReportId getReportId() {
            return ReportId.FP_REGISTER;
        }

        @Override
        public TestReportData generateReportData(ReportInstanceEntity instance) {
            return new TestReportData(42);
        }

        @Override
        public Class<? extends TestReportData> getStoredReportDataClass(ReportInstanceEntity reportInstance) {
            return null;
        }

        @Override
        public byte[] convertReportDataToFileType(ReportInstanceEntity reportInstance, TestReportData reportData,
            FileType fileType) {
            return new byte[0];
        }
    }

    private static final class TestReportData implements ReportDataInterface {

        private final int numberOfRecords;

        private TestReportData(int numberOfRecords) {
            this.numberOfRecords = numberOfRecords;
        }

        @Override
        public long getNumberOfRecords() {
            return numberOfRecords;
        }

        @Override
        public ReportMetaData getReportMetaData() {
            return new ReportMetaData(List.of());
        }
    }
}
