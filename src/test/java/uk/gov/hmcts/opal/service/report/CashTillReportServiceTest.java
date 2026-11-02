package uk.gov.hmcts.opal.service.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.opal.service.report.FileType.CSV;
import static uk.gov.hmcts.opal.service.report.FileType.PDF;
import static uk.gov.hmcts.opal.service.report.FileType.XML;
import static uk.gov.hmcts.opal.service.report.ReportId.CASH_TILL;

import jakarta.persistence.EntityNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.Month;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.cfg.DateTimeFeature;
import tools.jackson.databind.json.JsonMapper;
import uk.gov.hmcts.opal.common.docmosis.PDFGenerationService;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DestinationType;
import uk.gov.hmcts.opal.entity.MiscellaneousAccountEntity;
import uk.gov.hmcts.opal.entity.PaymentInEntity;
import uk.gov.hmcts.opal.entity.PaymentMethod;
import uk.gov.hmcts.opal.entity.ReportEntity;
import uk.gov.hmcts.opal.entity.ReportInstanceEntity;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.repository.DefendantAccountRepository;
import uk.gov.hmcts.opal.repository.MiscellaneousAccountRepository;
import uk.gov.hmcts.opal.repository.PaymentInRepository;
import uk.gov.hmcts.opal.repository.TillRepository;

class CashTillReportServiceTest {

    private static final ReportInstanceEntity REPORT_INSTANCE = new ReportInstanceEntity();
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
        .findAndAddModules()
        .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
        .build();

    private final TillRepository tillRepository = mock(TillRepository.class);
    private final PaymentInRepository paymentInRepository = mock(PaymentInRepository.class);
    private final DefendantAccountRepository defendantAccountRepository = mock(DefendantAccountRepository.class);
    private final MiscellaneousAccountRepository miscellaneousAccountRepository =
        mock(MiscellaneousAccountRepository.class);
    private final CashTillReportDataMapper reportDataMapper = new CashTillReportDataMapper(
        defendantAccountRepository,
        miscellaneousAccountRepository);
    private final PDFGenerationService pdfGenerationService = mock(PDFGenerationService.class);
    private final CashTillReportService service = new CashTillReportService(OBJECT_MAPPER,
        tillRepository,
        paymentInRepository,
        reportDataMapper,
        pdfGenerationService);

    @Test
    void getReportId_returnsCashTill() {
        assertThat(service.getReportId()).isEqualTo(CASH_TILL);
    }

    @Test
    void getNumberOfRecords_returnsRowCount() {
        CashTillReportData reportData = reportDataWithRows(List.of(validRow(), validRow()));

        assertThat(reportData.getNumberOfRecords()).isEqualTo(2);
    }

    @Test
    void getNumberOfRecords_whenRowsAreNull_returnsZero() {
        CashTillReportData reportData = reportDataWithRows(null);

        assertThat(reportData.getNumberOfRecords()).isZero();
    }

    @Test
    void getReportMetaData_whenMetadataIsNull_returnsEmptyMetadata() {
        CashTillReportData reportData = CashTillReportData.builder().reportMetaData(null).build();

        assertThat(reportData.getReportMetaData().getPdpoPartyIds()).isEmpty();
    }

    @Test
    void generateReportData_returnsMappedRowsForAllPaymentsInTill() {
        TillEntity till = till();
        PaymentInEntity defendantPayment = defendantPayment();
        PaymentInEntity miscellaneousPayment = miscellaneousPayment();
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321,"allocated_report":true}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class)))
            .thenReturn(List.of(defendantPayment, miscellaneousPayment));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(11L)))
            .thenReturn(List.of(defendantAccount()));
        when(miscellaneousAccountRepository.findAllByMiscellaneousAccountIdIn(List.of(22L)))
            .thenReturn(List.of(miscellaneousAccount()));

        CashTillReportData reportData = service.generateReportData(reportInstance);

        assertThat(reportData.getAllocatedReport()).isTrue();
        assertThat(reportData.getRows()).hasSize(2);
        assertThat(reportData).extracting(
            CashTillReportData::getBusinessUnit,
            CashTillReportData::getCashier,
            CashTillReportData::getCashTillNumber
        ).containsExactly("Central Unit", "Jamie", "7");
        assertThat(reportData.getRows()).extracting(
            CashTillReportRow::getDestinationType,
            CashTillReportRow::getDetails,
            CashTillReportRow::getPaymentMethod,
            CashTillReportRow::getAmount,
            CashTillReportRow::getReceipt,
            CashTillReportRow::getAllocated
        ).containsExactly(
            Tuple.tuple(CashTillDestinationType.FA, "ACC-001",
                CashTillPaymentMethod.NC, money("12.30"), true, true),
            Tuple.tuple(CashTillDestinationType.SA, "MISC-002",
                CashTillPaymentMethod.CQ, money("8.40"), false, false));
        assertThat(reportData.getRows()).extracting(CashTillReportRow::getPaymentDateTime).containsExactly(
            LocalDateTime.of(2026, Month.MAY, 3, 10, 15),
            LocalDateTime.of(2026, Month.MAY, 2, 9, 5));
        assertThat(reportData.getReportMetaData().getPdpoPartyIds())
            .containsExactly(new ParticipantIdentifier("11", PdplIdentifierType.DEFENDANT_ACCOUNT));

        verify(tillRepository).findById(321L);
        verify(paymentInRepository).findAll(anySpecification(), any(Sort.class));
        verify(defendantAccountRepository).findAllByDefendantAccountIdIn(List.of(11L));
        verify(miscellaneousAccountRepository).findAllByMiscellaneousAccountIdIn(List.of(22L));
    }

    @Test
    void generateReportData_mapsUnlinkedSuspensePayment() {
        TillEntity till = till();
        PaymentInEntity payment = unlinkedSuspensePayment();
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class))).thenReturn(List.of(payment));

        CashTillReportData reportData = service.generateReportData(reportInstance);

        assertThat(reportData.getRows()).singleElement().satisfies(row -> {
            assertThat(row.getDestinationType()).isEqualTo(CashTillDestinationType.SA);
            assertThat(row.getDetails()).isEqualTo("PAYMENTS_IN");
            assertThat(row.getAutoPayment()).isTrue();
            assertThat(row.getAmount()).isEqualByComparingTo("12.30");
        });
        assertThat(reportData.getReportMetaData().getPdpoPartyIds()).isEmpty();
    }

    @Test
    void generateReportData_whenParametersCannotBeParsed_throwsException() {
        ReportInstanceEntity reportInstance = reportInstance("{");

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Failed to parse Cash Till report parameters");
    }

    @Test
    void generateReportData_whenTillIdIsMissing_throwsException() {
        ReportInstanceEntity reportInstance = reportInstance("""
            {"allocated_report":true}
            """);

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till report till_id is required");
    }

    @Test
    void generateReportData_whenTillCannotBeFound_throwsException() {
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);
        when(tillRepository.findById(321L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(EntityNotFoundException.class)
            .hasMessage("Cash Till report till not found for till_id 321");
    }

    @Test
    void generateReportData_whenTillHasNoBusinessUnitName_throwsException() {
        TillEntity till = till();
        till.getBusinessUnit().setBusinessUnitName(" ");
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class)))
            .thenReturn(List.of(defendantPayment()));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(11L)))
            .thenReturn(List.of(defendantAccount()));

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till report till is missing a business unit name");
    }

    @Test
    void generateReportData_whenAssociatedRecordIdIsInvalid_throwsException() {
        TillEntity till = till();
        PaymentInEntity payment = defendantPayment();
        payment.setAssociatedRecordId("abc");
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class))).thenReturn(List.of(payment));

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Cash Till payment 1001 has invalid associated_record_id abc");
    }

    @Test
    void generateReportData_whenPaymentMethodIsMissing_returnsRowWithNullPaymentMethod() {
        TillEntity till = till();
        PaymentInEntity payment = defendantPayment();
        payment.setPaymentMethod(null);
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class))).thenReturn(List.of(payment));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(11L)))
            .thenReturn(List.of(defendantAccount()));

        CashTillReportData reportData = service.generateReportData(reportInstance);

        assertThat(reportData.getRows()).singleElement().satisfies(row ->
            assertThat(row.getPaymentMethod()).isNull());
    }

    @Test
    void generateReportData_whenDestinationTypeIsUnsupported_throwsException() {
        TillEntity till = till();
        PaymentInEntity payment = defendantPayment();
        payment.setDestinationType(DestinationType.C);
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class))).thenReturn(List.of(payment));
        when(defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(11L)))
            .thenReturn(List.of(defendantAccount()));

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Unsupported Cash Till destination type: C");
    }

    @Test
    void generateReportData_whenAssociatedRecordTypeIsMissing_throwsException() {
        TillEntity till = till();
        PaymentInEntity payment = defendantPayment();
        payment.setAssociatedRecordType(null);
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class))).thenReturn(List.of(payment));

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till payment 1001 is missing associated_record_type");
    }

    @Test
    void generateReportData_whenAssociatedRecordTypeIsUnsupported_throwsException() {
        TillEntity till = till();
        PaymentInEntity payment = defendantPayment();
        payment.setAssociatedRecordType(AssociatedRecordType.SUSPENSE_ITEMS);
        ReportInstanceEntity reportInstance = reportInstance("""
            {"till_id":321}
            """);

        when(tillRepository.findById(321L)).thenReturn(Optional.of(till));
        when(paymentInRepository.findAll(anySpecification(), any(Sort.class))).thenReturn(List.of(payment));

        assertThatThrownBy(() -> service.generateReportData(reportInstance))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till payment 1001 has unsupported associated_record_type suspense_items");
    }

    @Test
    void convertReportDataToFileType_whenPdfRequested_passesInstanceMetadata() {
        CashTillReportData reportData = allocatedReportData(List.of(olderRow(), newerRow()));
        ReportInstanceEntity reportInstance = ReportInstanceEntity.builder()
            .report(ReportEntity.builder().templateName("current-template.docx").build())
            .templateName("instance-template.docx")
            .createdTimestamp(LocalDateTime.of(2026, Month.MAY, 27, 9, 15, 30))
            .requestedAt(LocalDateTime.of(2026, Month.MAY, 27, 9, 0))
            .requestedBy(12345678L)
            .requestedByName("Some Body")
            .noOfRecords(42L)
            .build();
        PdfReportData<CashTillReportData> expectedPayload = new PdfReportData<>(
            LocalDateTime.of(2026, Month.MAY, 27, 9, 15, 30), "Some Body", 42L, reportData);

        byte[] pdf = {37, 80, 68, 70};
        when(pdfGenerationService.generatePdf("instance-template.docx", expectedPayload)).thenReturn(pdf);

        byte[] result = service.convertReportDataToFileType(reportInstance, reportData, PDF);

        assertThat(result).isEqualTo(pdf);
        verify(pdfGenerationService, times(1)).generatePdf(eq("instance-template.docx"), eq(expectedPayload));
    }

    @Test
    void convertReportDataToFileType_doesNotMutateInputRows() {
        CashTillReportRow olderRow = olderRow();
        CashTillReportRow newerRow = newerRow();
        List<CashTillReportRow> rows = new ArrayList<>(List.of(olderRow, newerRow));
        CashTillReportData reportData = allocatedReportData(rows);

        convert(reportData);

        assertThat(reportData.getRows()).containsExactly(olderRow, newerRow);
    }

    @Test
    void convertReportDataToFileType_whenFileTypeIsUnsupported_throwsException() {
        CashTillReportData reportData = reportData(validRow());

        assertThatThrownBy(() -> service.convertReportDataToFileType(REPORT_INSTANCE, reportData, XML))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till report only supports CSV or PDF conversion");
    }

    @Test
    void convertReportDataToFileType_whenCsvRequested_defersToReportCsvService() {
        CashTillReportData reportData = reportData(validRow());

        assertThatThrownBy(() -> service.convertReportDataToFileType(REPORT_INSTANCE, reportData, CSV))
            .isInstanceOf(UnsupportedOperationException.class)
            .hasMessage("CSV conversion is handled by ReportCSVService");
    }

    @Test
    void convertReportDataToFileType_whenReportDataIsNull_throwsException() {
        assertThatThrownBy(() -> service.convertReportDataToFileType(REPORT_INSTANCE, null, PDF))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till report data is required");
    }

    @Test
    void convertReportDataToFileType_whenRowsAreNull_throwsException() {
        CashTillReportData reportData = reportDataWithRows(null);

        assertThatThrownBy(() -> convert(reportData))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till report rows are required");
    }

    @Test
    void convertReportDataToFileType_whenRowIsNull_throwsException() {
        List<CashTillReportRow> rows = new ArrayList<>();
        rows.add(null);
        CashTillReportData reportData = reportDataWithRows(rows);

        assertThatThrownBy(() -> convert(reportData))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Cash Till report row 1 is required");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("missingFieldCases")
    void convertReportDataToFileType_whenMandatoryFieldIsMissing_throwsException(String description,
        Consumer<CashTillReportRow> change, String expectedMessage) {
        CashTillReportRow row = validRow();
        change.accept(row);

        assertThatThrownBy(() -> convert(reportData(row)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(expectedMessage);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidMoneyCases")
    void convertReportDataToFileType_moneyScaleTooHigh_throwsException(String description,
        Consumer<CashTillReportRow> change, String expectedMessage) {
        CashTillReportRow row = validRow();
        change.accept(row);

        assertThatThrownBy(() -> convert(reportData(row)))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage(expectedMessage);
    }

    @Test
    void cashTillReportData_mapsSnakeCaseJson() throws Exception {
        ObjectMapper mapper = JsonMapper.builder()
            .findAndAddModules()
            .disable(DateTimeFeature.WRITE_DATES_AS_TIMESTAMPS)
            .build();

        CashTillReportData reportData = mapper.readValue("""
            {
              "allocated_report": true,
              "business_unit": "Central",
              "cash_till_number": "22",
              "cashier": "Alex",
              "source": "BARCLAYCARD",
              "rows": [
                {
                  "payment_date_time": "2026-05-03T10:15:00",
                  "destination_type": "Fines Account",
                  "details": "ACC999",
                  "auto_payment": false,
                  "payment_method": "Cheque",
                  "amount": 1.20,
                  "receipt": true,
                  "balance": 1.20,
                  "allocated": false
                }
              ],
              "total_amount": "1.20"
            }
            """, CashTillReportData.class);

        assertThat(reportData.getAllocatedReport()).isTrue();
        assertThat(reportData.getCashTillNumber()).isEqualTo("22");
        assertThat(reportData.getCashier()).isEqualTo("Alex");
        assertThat(reportData.getTotalAmount()).isEqualTo(new BigDecimal("1.20"));
        assertThat(reportData.getNumberOfRecords()).isEqualTo(1);
        assertThat(reportData.getRows().getFirst().getDestinationType()).isEqualTo(CashTillDestinationType.FA);
        assertThat(reportData.getRows().getFirst().getPaymentMethod()).isEqualTo(CashTillPaymentMethod.CQ);
    }

    private static Stream<Arguments> missingFieldCases() {
        return Stream.of(
            missingFieldCase("business unit", row -> row.setBusinessUnit(null), "Business Unit"),
            missingFieldCase("cash till number", row -> row.setCashTillNumber(""), "Cash Till Number"),
            missingFieldCase("cashier", row -> row.setCashier(" "), "Cashier"),
            missingFieldCase("date", row -> row.setPaymentDateTime(null), "Date"),
            missingFieldCase("details", row -> row.setDetails(null), "Details"),
            missingFieldCase("auto payment", row -> row.setAutoPayment(null), "auto_payment"),
            missingFieldCase("receipt", row -> row.setReceipt(null), "Receipt"),
            missingFieldCase("amount", row -> row.setAmount(null), "Amount"),
            missingFieldCase("balance", row -> row.setBalance(null), "Balance"));
    }

    private static Stream<Arguments> invalidMoneyCases() {
        return Stream.of(
            invalidMoneyCase("amount", row -> row.setAmount(money("1.234")), "Amount"),
            invalidMoneyCase("balance", row -> row.setBalance(money("2.345")), "Balance"));
    }

    private static Arguments missingFieldCase(String description, Consumer<CashTillReportRow> change,
        String fieldName) {
        return Arguments.of(description, change, fieldName + " is required at Cash Till report row 1");
    }

    private static Arguments invalidMoneyCase(String description, Consumer<CashTillReportRow> change,
        String fieldName) {
        String message = fieldName + " must not have more than two decimal places at Cash Till report row 1";
        return Arguments.of(description, change, message);
    }

    private byte[] convert(CashTillReportData reportData) {
        return service.convertReportDataToFileType(REPORT_INSTANCE, reportData, PDF);
    }

    private static ReportInstanceEntity reportInstance(String reportParameters) {
        ReportInstanceEntity reportInstance = new ReportInstanceEntity();
        reportInstance.setReportParameters(reportParameters);
        return reportInstance;
    }

    private static CashTillReportData reportData(CashTillReportRow row) {
        return reportDataWithRows(List.of(row));
    }

    private static CashTillReportData reportDataWithRows(List<CashTillReportRow> rows) {
        return CashTillReportData.builder()
            .rows(rows)
            .build();
    }

    private static CashTillReportData allocatedReportData(List<CashTillReportRow> rows) {
        return CashTillReportData.builder()
            .allocatedReport(true)
            .rows(rows)
            .build();
    }

    private static CashTillReportRow newerRow() {
        return CashTillReportRow.builder()
            .paymentDateTime(LocalDateTime.of(2026, Month.MAY, 2, 14, 5))
            .destinationType(CashTillDestinationType.FA)
            .details("ACC123")
            .autoPayment(true)
            .paymentMethod(CashTillPaymentMethod.NC)
            .amount(money("12.3"))
            .receipt(true)
            .balance(money("12.30"))
            .allocated(true)
            .build();
    }

    private static CashTillReportRow olderRow() {
        return CashTillReportRow.builder()
            .paymentDateTime(LocalDateTime.of(2026, Month.MAY, 1, 9, 30))
            .destinationType(CashTillDestinationType.SA)
            .details("MISC123")
            .autoPayment(false)
            .paymentMethod(CashTillPaymentMethod.PO)
            .amount(money("7.50"))
            .receipt(false)
            .balance(money("99.00"))
            .allocated(false)
            .build();
    }

    private static CashTillReportRow validRow() {
        return CashTillReportRow.builder()
            .paymentDateTime(LocalDateTime.of(2026, Month.MAY, 3, 10, 15))
            .destinationType(CashTillDestinationType.FA)
            .details("ACC999")
            .autoPayment(false)
            .paymentMethod(CashTillPaymentMethod.CQ)
            .amount(money("1.20"))
            .receipt(true)
            .balance(money("1.20"))
            .allocated(false)
            .build();
    }

    private static BigDecimal money(String value) {
        return new BigDecimal(value);
    }

    private static Specification<PaymentInEntity> anySpecification() {
        return any();
    }

    private static TillEntity till() {
        return TillEntity.builder()
            .tillId(321L)
            .tillNumber((short) 7)
            .ownedBy("Jamie")
            .businessUnit(BusinessUnitEntity.builder()
                .businessUnitId((short) 66)
                .businessUnitName("Central Unit")
                .build())
            .build();
    }

    private static PaymentInEntity defendantPayment() {
        return PaymentInEntity.builder()
            .paymentInId(1001L)
            .paymentDate(LocalDateTime.of(2026, Month.MAY, 3, 10, 15))
            .paymentAmount(money("12.30"))
            .paymentMethod(PaymentMethod.NC)
            .destinationType(DestinationType.F)
            .associatedRecordType(AssociatedRecordType.DEFENDANT_ACCOUNTS)
            .associatedRecordId("11")
            .receipt(true)
            .autoPayment(false)
            .allocated(true)
            .build();
    }

    private static PaymentInEntity miscellaneousPayment() {
        return PaymentInEntity.builder()
            .paymentInId(1002L)
            .paymentDate(LocalDateTime.of(2026, Month.MAY, 2, 9, 5))
            .paymentAmount(money("8.40"))
            .paymentMethod(PaymentMethod.CQ)
            .destinationType(DestinationType.S)
            .associatedRecordType(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS)
            .associatedRecordId("22")
            .receipt(false)
            .autoPayment(true)
            .allocated(false)
            .build();
    }

    private static PaymentInEntity unlinkedSuspensePayment() {
        return PaymentInEntity.builder()
            .paymentInId(1003L)
            .paymentDate(LocalDateTime.of(2026, Month.MAY, 4, 11, 20))
            .paymentAmount(money("12.30"))
            .paymentMethod(PaymentMethod.NC)
            .destinationType(DestinationType.S)
            .receipt(false)
            .autoPayment(true)
            .allocated(false)
            .additionalInformation("""
                {"interface_name":"PAYMENTS_IN","additional_information":{"originator_reference":"99000001A"}}
                """)
            .build();
    }

    private static DefendantAccountEntity defendantAccount() {
        return DefendantAccountEntity.builder()
            .defendantAccountId(11L)
            .accountNumber("ACC-001")
            .build();
    }

    private static MiscellaneousAccountEntity miscellaneousAccount() {
        return MiscellaneousAccountEntity.builder()
            .miscellaneousAccountId(22L)
            .accountNumber("MISC-002")
            .build();
    }
}
