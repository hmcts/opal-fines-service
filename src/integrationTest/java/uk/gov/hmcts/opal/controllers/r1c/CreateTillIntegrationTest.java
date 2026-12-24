package uk.gov.hmcts.opal.controllers.r1c;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonRequestMatchesBundledSpec;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertJsonResponseMatchesBundledSpec;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;
import uk.gov.hmcts.opal.AbstractIntegrationWithSecurityTest;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.MiscellaneousAccountEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.PaymentInEntity;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.TillStatusEnum;
import uk.gov.hmcts.opal.exception.JsonSchemaValidationException;
import uk.gov.hmcts.opal.exception.JsonSchemaValidationException.JsonSchemaValidationError;
import uk.gov.hmcts.opal.exception.ReportGenerationException;
import uk.gov.hmcts.opal.repository.MiscellaneousAccountRepository;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.gov.hmcts.opal.repository.PaymentInRepository;
import uk.gov.hmcts.opal.repository.TillRepository;
import uk.gov.hmcts.opal.service.report.PreAllocatedCashTillService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@TestPropertySource(properties = "launchdarkly.default-flag-values.release-1c-payment=true")
@Sql(scripts = "classpath:db/insertData/insert_into_create_till.sql",
    executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_create_till.sql",
    executionPhase = Sql.ExecutionPhase.AFTER_TEST_CLASS)
@DisplayName("POST /tills - PO-11365")
@Tag("ExtendedTest")
// Spring injection is provided by the inherited AbstractIntegrationTest context.
@SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
class CreateTillIntegrationTest extends AbstractIntegrationWithSecurityTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    @MockitoBean private PreAllocatedCashTillService reportService;
    @Autowired private TillRepository tillRepository;
    @Autowired private PaymentInRepository paymentInRepository;
    @Autowired private MiscellaneousAccountRepository accountRepository;
    @Autowired private PartyRepository partyRepository;
    @Autowired private PlatformTransactionManager transactionManager;
    @PersistenceContext private EntityManager entityManager;

    @BeforeEach
    void permitPayments() {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions((short) 10, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
    }

    @Test
    @JiraStory("PO-11304")
    @JiraEpic("PO-11917")
    @DisplayName("Returns 404 for an authorised caller when the business unit does not exist")
    void postTills_returns404ForUnknownBusinessUnit() throws Exception {
        short unknownBusinessUnitId = Short.MAX_VALUE;
        userStateStub.addPermissions(unknownBusinessUnitId, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        long[] before = counts();
        ObjectNode request = request("F", "D", null, null).put("business_unit_id", unknownBusinessUnitId);

        postRequest(request)
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"))
            .andExpect(result -> assertThat(result.getResolvedException())
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Business unit not found: " + unknownBusinessUnitId));

        assertThat(counts()).containsExactly(before);
        verifyNoInteractions(reportService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @JiraStory("PO-11434")
    @JiraEpic("PO-11419")
    void postTills_rejectsMissingUserName(String name) throws Exception {
        userStateStub.getUserState().setName(name);
        long[] before = counts();

        postRequest(request("F", "D", null, null)).andExpect(status().isInternalServerError());

        assertThat(counts()).containsExactly(before);
        verifyNoInteractions(reportService);
    }

    @ParameterizedTest
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @MethodSource("scenarios")
    @Transactional
    void persistsScenarioWithoutDuplicatedPayer(String destination, String receivedFrom, String reason, String payer)
        throws Exception {
        ObjectNode request = request(destination, receivedFrom, reason, payer);
        assertJsonRequestMatchesBundledSpec(request, "/tills", "POST", "application/json");
        final long partiesBefore = partyRepository.count();
        final long accountsBefore = accountRepository.count();

        postRequest(request).andExpect(status().isCreated());

        PaymentInEntity payment = storedPayments().getFirst();
        TillEntity till = tillRepository.findById(payment.getTillEntity().getTillId()).orElseThrow();
        assertThat(till.getBusinessUnit().getBusinessUnitId()).isEqualTo((short) 10);
        assertThat(till.getOwnedBy()).isEqualTo("L010JG");
        assertThat(till.getOwnedByName()).isEqualTo("Pablo");
        assertThat(till.getStatus()).isEqualTo(TillStatusEnum.Created);
        assertThat(till.isAutoPayment()).isFalse();
        assertThat(till.getTotalAmount()).isEqualByComparingTo("12.50");
        assertThat(till.getPaymentsCount()).isEqualTo((short) 1);
        assertThat(storedPayments()).hasSize(1);
        assertThat(payment.getPaymentAmount()).isEqualByComparingTo("12.50");
        assertThat(payment.getDestinationType().name()).isEqualTo(destination);
        ObjectNode metadata = information(request).deepCopy();
        metadata.remove(List.of("payer_type", "payer_details", "third_party_payer_name"));
        assertThat(objectMapper.readTree(payment.getAdditionalInformation())).isEqualTo(metadata);
        assertThat(payment.getAdditionalInformation())
            .doesNotContain("payer_type", "payer_details", "Smith", "Company");
        if (destination.equals("F")) {
            assertThat(payment.getAssociatedRecordType()).isEqualTo(AssociatedRecordType.DEFENDANT_ACCOUNTS);
            assertThat(payment.getAssociatedRecordId()).isEqualTo("11365001");
            assertThat(payment.getThirdPartyPayerName()).isEqualTo(receivedFrom.equals("T") ? "Third party" : null);
        } else if (payer == null) {
            assertThat(payment.getAssociatedRecordType()).isNull();
            assertThat(payment.getAssociatedRecordId()).isNull();
        } else {
            assertParty(payment, payer, information(request).path("payer_details"));
        }
        assertThat(partyRepository.count()).isEqualTo(partiesBefore + (payer == null ? 0 : 1));
        assertThat(accountRepository.count()).isEqualTo(accountsBefore + (payer == null ? 0 : 1));
    }

    static Stream<Arguments> scenarios() {
        return Stream.of(
            Arguments.of("F", "D", null, null), Arguments.of("F", "T", null, null),
            Arguments.of("C", "A", null, "Individual"), Arguments.of("C", "T", null, "Organisation"),
            Arguments.of("S", "D", "OF", "Individual"), Arguments.of("S", "A", "FA", "Organisation"),
            Arguments.of("S", "T", "MS", "Individual"), Arguments.of("S", "D", "UN", null),
            Arguments.of("S", "A", "UN", "Individual"), Arguments.of("S", "T", "UN", "Organisation"));
    }

    @Test
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @Transactional
    void allocatesSeparateCourtFeeAndExcessWithOneDurablePayer() throws Exception {
        ObjectNode request = courtFeeOverpaymentRequest();
        assertJsonRequestMatchesBundledSpec(request, "/tills", "POST", "application/json");
        final long partiesBefore = partyRepository.count();
        final long accountsBefore = accountRepository.count();

        postRequest(request).andExpect(status().isCreated());

        List<PaymentInEntity> payments = storedPayments();
        assertThat(payments).hasSize(2);
        PaymentInEntity fee = payments.getFirst();
        PaymentInEntity excess = payments.getLast();
        assertThat(fee.getPaymentInId()).isLessThan(excess.getPaymentInId());
        assertThat(fee.getPaymentAmount()).isEqualByComparingTo("12.50");
        assertThat(excess.getPaymentAmount()).isEqualByComparingTo("7.50");
        assertThat(fee.getTillEntity().getTotalAmount()).isEqualByComparingTo("20.00");
        assertThat(fee.getTillEntity().getPaymentsCount()).isEqualTo((short) 2);
        assertThat(excess.getAssociatedRecordType()).isEqualTo(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS);
        assertThat(excess.getAssociatedRecordId()).isEqualTo(fee.getAssociatedRecordId());
        assertParty(fee, "Individual", information(request).path("payer_details"));
        assertThat(partyRepository.count()).isEqualTo(partiesBefore + 1);
        assertThat(accountRepository.count()).isEqualTo(accountsBefore + 1);

        ObjectNode metadata = information(request).deepCopy();
        metadata.remove(List.of("payer_type", "payer_details"));
        assertThat(objectMapper.readTree(fee.getAdditionalInformation())).isEqualTo(metadata);
        assertThat(objectMapper.readTree(excess.getAdditionalInformation()))
            .isEqualTo(metadata.deepCopy().put("number_of_items", 0));

        long tillId = fee.getTillEntity().getTillId();
        jdbcTemplate.update("CALL p_allocate_till(?, ?, ?, ?)", tillId, "L010JG", "Test User", (short) 10);
        assertThat(jdbcTemplate.update("DELETE FROM payments_in WHERE till_id = ? AND allocated", tillId)).isEqualTo(2);
        assertDurableCourtFeeTransactions(fee, excess);
    }

    @ParameterizedTest
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @ValueSource(strings = {"Individual", "Organisation"})
    @Transactional
    void persistsPayerNameAndOptionalAddressForCreditTransfer(String payer) throws Exception {
        ObjectNode request = request("C", "A", null, payer);
        ((ObjectNode) payment(request).path("payment_details")).put("method", "CT");
        ObjectNode details = (ObjectNode) information(request).path("payer_details");
        if (payer.equals("Individual")) {
            ((ObjectNode) details.path("individual")).put("title", "Ms").put("forenames", "Example");
        }
        details.put("address_line_1", "1 Street")
            .put("address_line_2", "Town").put("address_line_3", "County").put("postcode", "AB1 2CD");
        assertJsonRequestMatchesBundledSpec(request, "/tills", "POST", "application/json");
        postRequest(request).andExpect(status().isCreated());
        PaymentInEntity payment = storedPayments().getFirst();
        assertThat(payment.getPaymentMethod().name()).isEqualTo("CT");
        assertParty(payment, payer, details);
    }

    @ParameterizedTest
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @CsvSource({"NC,false", "NC,true", "CQ,false", "CQ,true", "PO,false", "PO,true", "CT,true"})
    @Transactional
    void preservesOptionalMetadataForEveryMethod(String method, boolean supplied) throws Exception {
        ObjectNode request = request("S", "D", "UN", null);
        ((ObjectNode) payment(request).path("payment_details")).put("method", method);
        ObjectNode information = information(request);
        if (supplied) {
            information.put("payment_reference", "").put("suspense_reason_detail", "Unidentified receipt");
        } else {
            information.remove(List.of("transfer_source", "payment_reference"));
        }
        assertJsonRequestMatchesBundledSpec(request, "/tills", "POST", "application/json");
        postRequest(request).andExpect(status().isCreated());
        PaymentInEntity payment = storedPayments().getFirst();
        assertThat(objectMapper.readTree(payment.getAdditionalInformation())).isEqualTo(information);
        assertThat(payment.getAssociatedRecordType()).isNull();
        assertThat(payment.getAssociatedRecordId()).isNull();
    }

    @Test
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @Transactional
    void preservesDistinctPerPaymentMetadata() throws Exception {
        ObjectNode request = request("F", "D", null, null);
        ObjectNode second = (ObjectNode) request("S", "A", "UN", null).path("payments_in").get(0);
        ((ObjectNode) second.path("additional_information")).put("payment_reference", "second");
        request.withArray("payments_in").add(second);
        postRequest(request).andExpect(status().isCreated());
        List<PaymentInEntity> payments = storedPayments();
        assertThat(payments).hasSize(2);
        assertThat(payments.get(0).getAdditionalInformation()).contains("reference-123").doesNotContain("second");
        assertThat(payments.get(1).getAdditionalInformation()).contains("second").doesNotContain("reference-123");
    }

    @ParameterizedTest
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @MethodSource("invalidRequests")
    void rejectsInvalidRequestWithoutPartialData(ObjectNode request) throws Exception {
        assertRejectedWithoutPartialData(request)
            .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    static Stream<ObjectNode> invalidRequests() {
        return Stream.of(
            changed("F", "D", null, null, r -> payment(r).remove("defendant_account_id")),
            changed("F", "D", null, null, r -> payment(r).put("defendant_account_id", 999999999)),
            changed("F", "D", null, null, r -> payment(r).put("defendant_account_id", 11365002)),
            changed("C", "A", null, "Individual", r -> payment(r).put("defendant_account_id", 11365001)),
            changed("S", "D", "UN", null, r -> payment(r).put("defendant_account_id", 11365001)),
            changed("F", "A", null, null, r -> { }), changed("C", "D", null, "Individual", r -> { }),
            changed("F", "D", null, "Individual", r -> { }),
            changed("F", "D", null, null, r -> {
                ((ObjectNode) payment(r).path("payment_details")).put("method", "CT");
                information(r).remove("transfer_source");
            }),
            changed("S", "D", "UN", null, r -> information(r).remove("suspense_note")),
            changed("C", "A", null, "Individual", r -> information(r).remove("court_fee_code")),
            changed("C", "A", null, "Individual", r -> information(r).remove("number_of_items")),
            changed("C", "A", null, "Individual", r -> information(r).put("number_of_items", 0)),
            changed("S", "D", "OF", "Individual", r -> information(r).put("suspense_reason_detail", "bad")),
            changed("F", "D", null, null, r -> information(r).put("court_fee_code", "FEE")),
            changed("F", "D", null, null, r -> information(r).put("suspense_note", "note")),
            changed("F", "D", null, null, r -> information(r).remove("payment_received_from")),
            changed("F", "D", null, null, r -> payment(r).remove("additional_information")),
            changed("F", "D", null, null, r -> r.set("additional_information", information(r).deepCopy())),
            changed("C", "A", null, "Individual", r -> information(r).put("payer_type", "Organisation")),
            changed("C", "A", null, "Individual", r -> ((ObjectNode) information(r).path("payer_details"))
                .putObject("organisation").put("organisation_name", "Mixed")),
            changed("F", "D", null, null, r -> ((ObjectNode) payment(r).path("payment_details"))
                .put("method", "Notes & Coins")),
            changed("F", "D", null, null, r -> ((ObjectNode) payment(r).path("payment_details"))
                .put("destination_type", "Fines")),
            changed("F", "D", null, null, r -> information(r).put("payment_received_from", "Defendant")),
            changed("F", "D", null, null, r -> information(r).put("transfer_source", "NatWest")),
            changed("S", "D", "UN", null, r -> information(r).put("suspense_reason_code", "Unidentified amount")));
    }

    @ParameterizedTest
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @MethodSource("missingPayerFields")
    void rejectsMissingPayerFieldsWithoutPartialData(String destination, String receivedFrom, String reason,
                                                     String payer, List<String> missingFields) throws Exception {
        ObjectNode request = request(destination, receivedFrom, reason, payer);
        information(request).remove(missingFields);

        MvcResult result = assertRejectedWithoutPartialData(request)
            .andExpect(jsonPath("$.detail").value("The request does not conform to the required JSON schema"))
            .andReturn();
        assertThat(result.getResolvedException()).isInstanceOfSatisfying(JsonSchemaValidationException.class,
            exception -> assertThat(exception.getValidationErrors())
                .filteredOn(error -> "required".equals(error.keyword()))
                .extracting(JsonSchemaValidationError::property)
                .containsAll(missingFields));
    }

    static Stream<Arguments> missingPayerFields() {
        List<String> structuredPayerFields = List.of("payer_type", "payer_details");
        return Stream.of(
            Arguments.of("F", "T", null, null, List.of("third_party_payer_name")),
            Arguments.of("C", "A", null, "Individual", structuredPayerFields),
            Arguments.of("C", "T", null, "Organisation", structuredPayerFields),
            Arguments.of("S", "D", "OF", "Individual", structuredPayerFields),
            Arguments.of("S", "A", "FA", "Organisation", structuredPayerFields),
            Arguments.of("S", "T", "MS", "Individual", structuredPayerFields),
            Arguments.of("C", "A", null, "Individual", List.of("payer_type")),
            Arguments.of("C", "A", null, "Individual", List.of("payer_details")));
    }

    @Test
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    void explainsWhyBlankThirdPartyPayerNameIsRejected() throws Exception {
        ObjectNode request = request("F", "T", null, null);
        information(request).put("third_party_payer_name", " ");

        assertRejectedWithoutPartialData(request)
            .andExpect(jsonPath("$.detail").value("third_party_payer_name is required and must not be blank"));
    }

    @ParameterizedTest
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @ValueSource(ints = {0, 1, 2})
    void rejectsInvalidPaymentInAnyPositionWithoutPartialData(int invalidPosition) throws Exception {
        ObjectNode request = request("C", "A", null, "Individual");
        ObjectNode invalidPayment = payment(request("F", "D", null, null)).put("defendant_account_id", 11365002);
        request.withArray("payments_in")
            .add(payment(request("S", "A", "FA", "Organisation")))
            .insert(invalidPosition, invalidPayment);
        assertJsonRequestMatchesBundledSpec(request, "/tills", "POST", "application/json");

        assertRejectedWithoutPartialData(request)
            .andExpect(jsonPath("$.detail")
                .value("defendant_account_id 11365002 must identify an existing account in business_unit_id 10"));
    }

    @ParameterizedTest
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    @ValueSource(strings = {"MISSING", "OTHERFEE"})
    void rejectsCourtFeeCodeUnavailableInTheTillBusinessUnit(String courtFeeCode) throws Exception {
        ObjectNode request = courtFeeOverpaymentRequest();
        ObjectNode invalid = request("C", "A", null, "Organisation");
        information(invalid).put("court_fee_code", courtFeeCode);
        request.withArray("payments_in").add(payment(invalid));
        assertJsonRequestMatchesBundledSpec(request, "/tills", "POST", "application/json");

        MvcResult response = assertRejectedWithoutPartialData(request)
            .andExpect(jsonPath("$.detail").value(
                "court_fee_code " + courtFeeCode + " must identify exactly one Court Fee in business_unit_id 10"))
            .andReturn();
        assertJsonResponseMatchesBundledSpec(objectMapper.readTree(response.getResponse().getContentAsString()),
            "/tills", "POST", 400, MediaType.APPLICATION_PROBLEM_JSON_VALUE);
    }

    @Test
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    void rollsBackDurablePayerWhenReportCreationFails() throws Exception {
        long[] before = counts();
        when(reportService.createPreAllocatedReportInstance(anyLong(), anyLong(), anyString()))
            .thenThrow(new ReportGenerationException("Report failed", new RuntimeException()));
        postRequest(courtFeeOverpaymentRequest()).andExpect(status().isInternalServerError());
        assertThat(counts()).containsExactly(before);
    }

    @Test
    @JiraStory("PO-11365")
    @JiraEpic("PO-2439")
    void requiresTokenAndBusinessUnitPermission() throws Exception {
        mockMvc.perform(post("/tills").contentType(MediaType.APPLICATION_JSON)
                .content(request("F", "D", null, null).toString())).andExpect(status().isUnauthorized());
        userStateStub.setupWithNoPermissions();
        postRequest(request("F", "D", null, null)).andExpect(status().isForbidden());
    }

    private void assertParty(PaymentInEntity payment, String payer, JsonNode details) {
        assertThat(payment.getAssociatedRecordType()).isEqualTo(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS);
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            MiscellaneousAccountEntity account = accountRepository
                .findById(Long.valueOf(payment.getAssociatedRecordId())).orElseThrow();
            assertThat(account.getBusinessUnit().getBusinessUnitId()).isEqualTo((short) 10);
            assertThat(account.getAccountNumber()).isNotBlank();
            PartyEntity party = account.getParty();
            JsonNode individual = details.path("individual");
            assertThat(party.isOrganisation()).isEqualTo(payer.equals("Organisation"));
            assertThat(party.getTitle()).isEqualTo(individual.path("title").asString(null));
            assertThat(party.getForenames()).isEqualTo(individual.path("forenames").asString(null));
            assertThat(party.getSurname()).isEqualTo(individual.path("surname").asString(null));
            assertThat(party.getOrganisationName())
                .isEqualTo(details.path("organisation").path("organisation_name").asString(null));
            assertThat(party.getAddressLine1()).isEqualTo(details.path("address_line_1").asString(null));
            assertThat(party.getAddressLine2()).isEqualTo(details.path("address_line_2").asString(null));
            assertThat(party.getAddressLine3()).isEqualTo(details.path("address_line_3").asString(null));
            assertThat(party.getPostcode()).isEqualTo(details.path("postcode").asString(null));
        });
    }

    private void assertDurableCourtFeeTransactions(PaymentInEntity fee, PaymentInEntity excess) {
        List<Map<String, Object>> transactions = jdbcTemplate.queryForList("""
            SELECT st.transaction_type::text AS transaction_type, st.amount, st.suspense_item_id,
                   st.additional_information::text AS metadata, p.party_id, cfr.overpayment,
                   cfr.number_of_items::integer AS number_of_items, cf.court_fee_code, n.note_text
              FROM suspense_transactions st
              JOIN miscellaneous_accounts ma ON st.associated_record_type = 'miscellaneous_accounts'
                   AND st.associated_record_id = ma.miscellaneous_account_id::text
              JOIN parties p ON p.party_id = ma.party_id
              JOIN court_fees_received cfr ON cfr.suspense_transaction_id = st.suspense_transaction_id
              LEFT JOIN court_fees cf ON cf.court_fee_id = cfr.court_fee_id
              JOIN notes n ON n.associated_record_type = 'suspense_items'
                   AND n.associated_record_id = st.suspense_item_id::text
             WHERE st.additional_information ->> 'payment_in_id' IN (?, ?)
               AND ma.miscellaneous_account_id = ?
             ORDER BY st.transaction_type::text
            """, fee.getPaymentInId().toString(), excess.getPaymentInId().toString(),
            Long.valueOf(fee.getAssociatedRecordId()));

        assertThat(transactions).satisfiesExactly(
            row -> assertThat(row).containsEntry("transaction_type", "CF")
                .containsEntry("amount", new BigDecimal("12.50")).containsEntry("court_fee_code", "FEE")
                .containsEntry("overpayment", false).containsEntry("number_of_items", 2),
            row -> assertThat(row).containsEntry("transaction_type", "OC")
                .containsEntry("amount", new BigDecimal("7.50")).containsEntry("court_fee_code", null)
                .containsEntry("overpayment", true).containsEntry("number_of_items", 0));
        assertThat(transactions).extracting(row -> row.get("suspense_item_id")).doesNotContainNull()
            .containsOnly(transactions.getFirst().get("suspense_item_id"));
        assertThat(transactions).extracting(row -> row.get("party_id")).doesNotContainNull()
            .containsOnly(transactions.getFirst().get("party_id"));
        assertThat(transactions).allSatisfy(row -> {
            assertThat(row.get("note_text")).isEqualTo("Payment note");
            JsonNode metadata = objectMapper.readTree((String) row.get("metadata"));
            assertThat(metadata.path("payment_received_from").asString()).isEqualTo("A");
            assertThat(metadata.path("payment_reference").asString()).isEqualTo("reference-123");
            assertThat(metadata.path("transfer_source").asString()).isEqualTo("NATWEST");
            assertThat(metadata.path("payer_details").path("individual").path("surname").isNull()).isTrue();
        });
    }

    private List<PaymentInEntity> storedPayments() {
        ArgumentCaptor<Long> id = ArgumentCaptor.forClass(Long.class);
        verify(reportService).createPreAllocatedReportInstance(id.capture(), anyLong(), anyString());
        // Read the stored JSON and associations back from the database inside the test transaction.
        entityManager.flush();
        entityManager.clear();
        return paymentInRepository.findByTillEntity_TillIdOrderByPaymentDateAscPaymentInIdAsc(id.getValue());
    }

    private long[] counts() {
        return new long[] {tillRepository.count(), paymentInRepository.count(), accountRepository.count(),
            partyRepository.count()};
    }

    private ResultActions assertRejectedWithoutPartialData(ObjectNode request) throws Exception {
        long[] before = counts();
        ResultActions response = postRequest(request).andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
        assertThat(counts()).containsExactly(before);
        verifyNoInteractions(reportService);
        return response;
    }

    private ResultActions postRequest(ObjectNode request) throws Exception {
        return mockMvc.perform(post("/tills").with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .contentType(MediaType.APPLICATION_JSON).content(request.toString()));
    }

    private static ObjectNode changed(String destination, String receivedFrom, String reason, String payer,
                                      Consumer<ObjectNode> change) {
        ObjectNode request = request(destination, receivedFrom, reason, payer);
        change.accept(request);
        return request;
    }

    private static ObjectNode courtFeeOverpaymentRequest() {
        ObjectNode request = request("C", "A", null, "Individual");
        ((ObjectNode) payment(request).path("payment_details")).put("amount", 20);
        return request;
    }

    static ObjectNode request(String destination, String receivedFrom, String reason, String payer) {
        ObjectNode request = JSON.createObjectNode().put("business_unit_id", 10);
        ObjectNode payment = request.putArray("payments_in").addObject();
        if (destination.equals("F")) {
            payment.put("defendant_account_id", 11365001);
        }
        payment.putObject("payment_details").put("amount", 12.50).put("method", "NC")
            .put("destination_type", destination).put("allocation_type", destination.equals("S") ? reason : "FULL");
        ObjectNode information = payment.putObject("additional_information").put("payment_received_from", receivedFrom)
            .put("payment_reference", "reference-123").put("transfer_source", "NATWEST");
        if (destination.equals("F") && receivedFrom.equals("T")) {
            information.put("third_party_payer_name", "Third party");
        }
        if (!destination.equals("F")) {
            information.put("suspense_note", "Payment note");
        }
        if (destination.equals("C")) {
            information.put("court_fee_code", "FEE").put("number_of_items", 2);
        } else if (destination.equals("S")) {
            information.put("suspense_reason_code", reason);
            if ("UN".equals(reason)) {
                information.put("suspense_reason_detail", "Unidentified receipt");
            }
        }
        if (payer != null) {
            information.put("payer_type", payer);
            ObjectNode details = information.putObject("payer_details");
            if (payer.equals("Individual")) {
                details.putObject("individual").put("surname", "Smith");
            } else {
                details.putObject("organisation").put("organisation_name", "Company");
            }
        }
        return request;
    }

    private static ObjectNode payment(ObjectNode request) {
        return (ObjectNode) request.path("payments_in").get(0);
    }

    static ObjectNode information(ObjectNode request) {
        return (ObjectNode) payment(request).path("additional_information");
    }
}
