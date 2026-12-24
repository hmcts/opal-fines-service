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

import jakarta.persistence.EntityNotFoundException;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.TestPropertySource;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.DestinationType;
import uk.gov.hmcts.opal.entity.PaymentInEntity;
import uk.gov.hmcts.opal.entity.PaymentMethod;
import uk.gov.hmcts.opal.entity.TillEntity;
import uk.gov.hmcts.opal.entity.TillStatusEnum;
import uk.gov.hmcts.opal.exception.ReportGenerationException;
import uk.gov.hmcts.opal.repository.PaymentInRepository;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.gov.hmcts.opal.repository.MiscellaneousAccountRepository;
import uk.gov.hmcts.opal.repository.TillRepository;
import uk.gov.hmcts.opal.service.report.PreAllocatedCashTillService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

@TestPropertySource(properties = "launchdarkly.default-flag-values.release-1c-payment=true")
@DisplayName("POST /tills integration tests")
@Tag("ExtendedTest")
class CreateTillIntegrationTest extends AbstractIntegrationTest {

    @MockitoBean
    private PreAllocatedCashTillService preAllocatedCashTillService;

    @Autowired
    private TillRepository tillRepository;

    @Autowired
    private PaymentInRepository paymentInRepository;

    @Autowired
    private PartyRepository partyRepository;

    @Autowired
    private MiscellaneousAccountRepository miscellaneousAccountRepository;

    private static final String URL = "/tills";
    private static final short BUSINESS_UNIT_ID = 10;
    private static final String SCHEMA_VALIDATION_ERROR_DETAIL =
        "The request does not conform to the required JSON schema";
    private static final String UNREADABLE_REQUEST_ERROR_DETAIL =
        "The request body could not be read. It may be missing or invalid JSON.";
    private static final String VALID_PAYMENT_DETAILS = """
        {
          "amount": 12.34,
          "method": "Notes & Coins",
          "destination_type": "Fines",
          "allocation_type": "FULL",
          "additional_information": "Third Party",
          "third_party_payer_name": "Test third-party payer"
        }
        """;
    private static final String VALID_REQUEST = """
        {
          "business_unit_id": 10,
          "additional_information": {
            "payer_type": "Individual",
            "transfer_source": "NatWest"
          },
          "payments_in": [
            {
              "defendant_account_id": 123,
              "payment_details": %s
            }
          ]
        }
        """.formatted(VALID_PAYMENT_DETAILS);

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsRequestWithoutToken() throws Exception {
        mockMvc.perform(post(URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST))
            .andExpect(status().isUnauthorized());
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsRequestWithoutBusinessUnitId() throws Exception {
        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
            .content(VALID_REQUEST.replace("\"business_unit_id\": 10,", "")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value(SCHEMA_VALIDATION_ERROR_DETAIL));
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsEmptyPayments() throws Exception {
        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"business_unit_id\":3630,\"payments_in\":[]}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value(SCHEMA_VALIDATION_ERROR_DETAIL));
    }

    @ParameterizedTest
    @MethodSource("invalidRequestBodies")
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsInvalidRequest(String request) throws Exception {
        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value(SCHEMA_VALIDATION_ERROR_DETAIL));
    }

    @ParameterizedTest
    @MethodSource("unreadableRequestBodies")
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsUnreadableRequest(String request) throws Exception {
        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail").value(UNREADABLE_REQUEST_ERROR_DETAIL))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/message-not-readable"));
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsCallerWithoutBusinessUnitPermission() throws Exception {
        userStateStub.setupWithNoPermissions();

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST))
            .andExpect(status().isForbidden());
    }

    @Test
    @JiraStory("PO-11304")
    @JiraEpic("PO-11917")
    @DisplayName("Returns 404 for an authorised caller when the business unit does not exist")
    void postTills_returns404ForUnknownBusinessUnit() throws Exception {
        short unknownBusinessUnitId = Short.MAX_VALUE;
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(unknownBusinessUnitId, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        long tillsBefore = tillRepository.count();
        long paymentsBefore = paymentInRepository.count();

        String request = VALID_REQUEST.replace("\"business_unit_id\": " + BUSINESS_UNIT_ID,
            "\"business_unit_id\": " + unknownBusinessUnitId);
        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"))
            .andExpect(result -> assertThat(result.getResolvedException())
                .isInstanceOf(EntityNotFoundException.class)
                .hasMessage("Business unit not found: " + unknownBusinessUnitId));

        assertThat(tillRepository.count()).isEqualTo(tillsBefore);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore);
        verifyNoInteractions(preAllocatedCashTillService);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t"})
    @JiraStory("PO-11434")
    @JiraEpic("PO-11419")
    void postTills_rejectsMissingUserName(String name) throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        userStateStub.getUserState().setName(name);
        long tillsBefore = tillRepository.count();
        long paymentsBefore = paymentInRepository.count();

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST))
            .andExpect(status().isInternalServerError());

        assertThat(tillRepository.count()).isEqualTo(tillsBefore);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore);
        verifyNoInteractions(preAllocatedCashTillService);
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_createsTillForAuthorisedFinesPayment() throws Exception {
        // Arrange
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        long tillsBefore = tillRepository.count();
        long paymentsBefore = paymentInRepository.count();
        long partiesBefore = partyRepository.count();
        long miscellaneousAccountsBefore = miscellaneousAccountRepository.count();

        // Act
        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST))
            .andExpect(status().isCreated());

        // Assert
        ArgumentCaptor<Long> tillIdCaptor = ArgumentCaptor.forClass(Long.class);
        verify(preAllocatedCashTillService).createPreAllocatedReportInstance(
            tillIdCaptor.capture(), anyLong(), anyString());

        Long tillId = tillIdCaptor.getValue();
        TillEntity till = tillRepository.findById(tillId).orElseThrow();
        List<PaymentInEntity> payments =
            paymentInRepository.findByTillEntity_TillIdOrderByPaymentDateAscPaymentInIdAsc(tillId);

        assertThat(tillRepository.count()).isEqualTo(tillsBefore + 1);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore + 1);
        assertThat(partyRepository.count()).isEqualTo(partiesBefore);
        assertThat(miscellaneousAccountRepository.count()).isEqualTo(miscellaneousAccountsBefore);
        assertThat(till.getBusinessUnit().getBusinessUnitId()).isEqualTo(BUSINESS_UNIT_ID);
        assertThat(till.getOwnedBy()).isEqualTo("L010JG");
        assertThat(till.getStatus()).isEqualTo(TillStatusEnum.Created);
        assertThat(till.getTotalAmount()).isEqualByComparingTo("12.34");
        assertThat(till.getPaymentsCount()).isEqualTo((short) 1);
        assertThat(till.isAutoPayment()).isFalse();
        assertThat(till.getOwnedByName()).isEqualTo("Pablo");

        assertThat(payments).singleElement().satisfies(payment -> {
            assertThat(payment.getTillEntity().getTillId()).isEqualTo(tillId);
            assertThat(payment.getPaymentAmount()).isEqualByComparingTo("12.34");
            assertThat(payment.getPaymentMethod()).isEqualTo(PaymentMethod.NC);
            assertThat(payment.getDestinationType()).isEqualTo(DestinationType.F);
            assertThat(payment.getAllocationType()).isEqualTo("FULL");
            assertThat(payment.getAssociatedRecordType()).isEqualTo(AssociatedRecordType.DEFENDANT_ACCOUNTS);
            assertThat(payment.getAssociatedRecordId()).isEqualTo("123");
            assertThat(payment.getThirdPartyPayerName()).isEqualTo("Test third-party payer");
            JsonNode additionalInformation = objectMapper.readTree(payment.getAdditionalInformation());
            assertThat(additionalInformation.isObject()).isTrue();
            assertThat(additionalInformation.path("payment_received_from").asString()).isEqualTo("T");
            assertThat(additionalInformation.path("additional_information").path("transfer_source").asString())
                .isEqualTo("NATWEST");
        });
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rollsBackTillAndPaymentsWhenPreAllocatedReportCreationFails() throws Exception {
        assertRollbackOnReportCreationFailure(VALID_REQUEST);
    }

    @Test
    @JiraStory("PO-11364")
    @JiraEpic("PO-11360")
    void postTills_rollsBackTillPaymentPartyAndMiscAccountWhenReportCreationFailsForCourtFee() throws Exception {
        assertRollbackOnReportCreationFailure(requestWithPayerDetails("Court Fee"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"Suspense", "Court Fee"})
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_supportsCourtFeeAndQualifyingSuspenseDestinations(String destinationType) throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        final long tillsBefore = tillRepository.count();
        final long paymentsBefore = paymentInRepository.count();
        final long partiesBefore = partyRepository.count();
        final long miscellaneousAccountsBefore = miscellaneousAccountRepository.count();

        String request = requestWithPayerDetails(destinationType);

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isCreated());

        ArgumentCaptor<Long> tillIdCaptor = ArgumentCaptor.forClass(Long.class);
        verify(preAllocatedCashTillService).createPreAllocatedReportInstance(
            tillIdCaptor.capture(), anyLong(), anyString());

        List<PaymentInEntity> createdPayments = paymentInRepository
            .findByTillEntity_TillIdOrderByPaymentDateAscPaymentInIdAsc(tillIdCaptor.getValue());
        JsonNode additionalInformation = objectMapper.readTree(createdPayments.getFirst().getAdditionalInformation());

        assertThat(tillRepository.count()).isEqualTo(tillsBefore + 1);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore + 1);
        assertThat(partyRepository.count()).isEqualTo(partiesBefore + 1);
        assertThat(miscellaneousAccountRepository.count()).isEqualTo(miscellaneousAccountsBefore + 1);
        assertThat(additionalInformation.path("additional_information").path("payer_type").isMissingNode()).isTrue();
        assertThat(additionalInformation.path("additional_information").path("payer_details").isMissingNode()).isTrue();
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_linksCourtFeeAndOverpaymentPairToSameMiscellaneousAccount() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        long paymentsBefore = paymentInRepository.count();
        long miscellaneousAccountsBefore = miscellaneousAccountRepository.count();

        String request = """
            {
              "business_unit_id": 10,
              "additional_information": {
                "suspense_reason_code": "Fines Overpayment"
              },
              "payments_in": [
                {
                  "additional_information": {
                    "payer_type": "Individual",
                    "payer_details": {
                      "address_line_1": "10 Sample Street",
                      "postcode": "AB1 2CD",
                      "individual": {
                        "forenames": "Jane",
                        "surname": "Doe"
                      }
                    }
                  },
                  "payment_details": {
                    "amount": 10.00,
                    "method": "Notes & Coins",
                    "destination_type": "Court Fee",
                    "allocation_type": "FULL",
                    "additional_information": "Defendant"
                  }
                },
                {
                  "additional_information": {
                    "payer_type": "Individual",
                    "payer_details": {
                      "address_line_1": "10 Sample Street",
                      "postcode": "AB1 2CD",
                      "individual": {
                        "forenames": "Jane",
                        "surname": "Doe"
                      }
                    }
                  },
                  "payment_details": {
                    "amount": 2.34,
                    "method": "Notes & Coins",
                    "destination_type": "Suspense",
                    "allocation_type": "FULL",
                    "additional_information": "Defendant"
                  }
                }
              ]
            }
            """;

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(request))
            .andExpect(status().isCreated());

        ArgumentCaptor<Long> tillIdCaptor = ArgumentCaptor.forClass(Long.class);
        verify(preAllocatedCashTillService).createPreAllocatedReportInstance(
            tillIdCaptor.capture(), anyLong(), anyString());

        List<PaymentInEntity> payments =
            paymentInRepository.findByTillEntity_TillIdOrderByPaymentDateAscPaymentInIdAsc(tillIdCaptor.getValue());

        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore + 2);
        assertThat(miscellaneousAccountRepository.count()).isEqualTo(miscellaneousAccountsBefore + 2);
        assertThat(payments).hasSize(2);
        assertThat(payments).extracting(PaymentInEntity::getAssociatedRecordType)
            .containsOnly(AssociatedRecordType.MISCELLANEOUS_ACCOUNTS);
        assertThat(payments).extracting(PaymentInEntity::getAssociatedRecordId)
            .doesNotContainNull()
            .doesNotHaveDuplicates();
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsSuspensePaymentWithUnidentifiedReason() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        long tillsBefore = tillRepository.count();
        long paymentsBefore = paymentInRepository.count();
        long partiesBefore = partyRepository.count();
        long miscellaneousAccountsBefore = miscellaneousAccountRepository.count();

        String suspenseRequest = """
            {
              "business_unit_id": 10,
              "additional_information": {
                "suspense_reason_code": "Unidentified amount"
              },
              "payments_in": [
                {
                  "payment_details": {
                    "amount": 12.34,
                    "method": "Notes & Coins",
                    "destination_type": "Suspense",
                    "allocation_type": "FULL",
                    "additional_information": "Defendant"
                  }
                }
              ]
            }
            """;

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(suspenseRequest))
            .andExpect(status().isCreated())
            .andExpect(content().string(""));

        ArgumentCaptor<Long> tillIdCaptor = ArgumentCaptor.forClass(Long.class);
        verify(preAllocatedCashTillService).createPreAllocatedReportInstance(
            tillIdCaptor.capture(), anyLong(), anyString());

        List<PaymentInEntity> payments =
            paymentInRepository.findByTillEntity_TillIdOrderByPaymentDateAscPaymentInIdAsc(tillIdCaptor.getValue());

        assertThat(tillRepository.count()).isEqualTo(tillsBefore + 1);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore + 1);
        assertThat(partyRepository.count()).isEqualTo(partiesBefore);
        assertThat(miscellaneousAccountRepository.count()).isEqualTo(miscellaneousAccountsBefore);
        assertThat(payments).singleElement().satisfies(payment -> {
            assertThat(payment.getAssociatedRecordType()).isNull();
            assertThat(payment.getAssociatedRecordId()).isNull();
        });
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsUnidentifiedSuspenseWhenPayerInformationIsSupplied() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        long tillsBefore = tillRepository.count();
        long paymentsBefore = paymentInRepository.count();
        long partiesBefore = partyRepository.count();
        long miscellaneousAccountsBefore = miscellaneousAccountRepository.count();

        String suspenseRequest = requestWithPayerDetails("Suspense")
            .replace("\"suspense_reason_code\": \"Fines Overpayment\"",
                "\"suspense_reason_code\": \"Unidentified amount\"");

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(suspenseRequest))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail")
                .value("additional_information.payer_type and payer_details must not be supplied for "
                    + "suspense reason UN"));

        assertThat(tillRepository.count()).isEqualTo(tillsBefore);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore);
        assertThat(partyRepository.count()).isEqualTo(partiesBefore);
        assertThat(miscellaneousAccountRepository.count()).isEqualTo(miscellaneousAccountsBefore);
        verifyNoInteractions(preAllocatedCashTillService);
    }

    @Test
    @JiraStory("PO-3630")
    @JiraEpic("PO-2439")
    void postTills_rejectsFinesPaymentWithoutDefendantAccount() throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        long tillsBefore = tillRepository.count();
        long paymentsBefore = paymentInRepository.count();

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(VALID_REQUEST.replace("\"defendant_account_id\": 123,", "")))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.detail")
                .value("defendant_account_id is required for fines payments"));

        assertThat(tillRepository.count()).isEqualTo(tillsBefore);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore);
        verifyNoInteractions(preAllocatedCashTillService);
    }

    static Stream<String> invalidRequestBodies() {
        return Stream.of(
            "{\"business_unit_id\":3630}",
            "{\"business_unit_id\":3630,\"payments_in\":[{}]}",
            requestWithPaymentDetails("""
                {"method":"Notes & Coins","destination_type":"Fines","allocation_type":"FULL",
                 "additional_information":"Third Party"}
                """),
            requestWithPaymentDetails("""
                {"amount":12.34,"destination_type":"Fines","allocation_type":"FULL",
                 "additional_information":"Third Party"}
                """),
            requestWithPaymentDetails("""
                {"amount":12.34,"method":"Notes & Coins","allocation_type":"FULL",
                 "additional_information":"Third Party"}
                """),
            requestWithPaymentDetails("""
                {"amount":12.34,"method":"Notes & Coins","destination_type":"Fines",
                 "additional_information":"Third Party"}
                """),
            requestWithPaymentDetails("""
                {"amount":12.34,"method":"Notes & Coins","destination_type":"Fines","allocation_type":"FULL"}
                """)
        );
    }

    static Stream<String> unreadableRequestBodies() {
        return Stream.of(
            requestWithPaymentDetails(VALID_PAYMENT_DETAILS.replace("Notes & Coins", "XX")),
            requestWithPaymentDetails(VALID_PAYMENT_DETAILS.replace("Fines", "X")),
            requestWithPaymentDetails(VALID_PAYMENT_DETAILS.replace("Third Party", "X"))
        );
    }

    private static String requestWithPaymentDetails(String paymentDetails) {
        return VALID_REQUEST.replace(VALID_PAYMENT_DETAILS, paymentDetails);
    }

    private void assertRollbackOnReportCreationFailure(String requestBody) throws Exception {
        userStateStub.setupWithNoPermissions();
        userStateStub.addPermissions(BUSINESS_UNIT_ID, FinesPermission.PROCESS_AND_ALLOCATE_PAYMENTS);
        final long tillsBefore = tillRepository.count();
        final long paymentsBefore = paymentInRepository.count();
        final long partiesBefore = partyRepository.count();
        final long miscellaneousAccountsBefore = miscellaneousAccountRepository.count();
        when(preAllocatedCashTillService.createPreAllocatedReportInstance(anyLong(), anyLong(), anyString()))
            .thenThrow(new ReportGenerationException("Report creation failed", new RuntimeException()));

        mockMvc.perform(post(URL)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
            .andExpect(status().isInternalServerError())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Report Generation Failed"))
            .andExpect(jsonPath("$.detail").value("Unable to generate the requested report"))
            .andExpect(jsonPath("$.retriable").value(true));

        assertThat(tillRepository.count()).isEqualTo(tillsBefore);
        assertThat(paymentInRepository.count()).isEqualTo(paymentsBefore);
        assertThat(partyRepository.count()).isEqualTo(partiesBefore);
        assertThat(miscellaneousAccountRepository.count()).isEqualTo(miscellaneousAccountsBefore);
    }

    private static String requestWithPayerDetails(String destinationType) {
        String topLevelAdditionalInformation = "";
        if ("Suspense".equals(destinationType)) {
            topLevelAdditionalInformation = """
              "additional_information": {
                "suspense_reason_code": "Fines Overpayment"
              },
                """;
        }

        return """
            {
              "business_unit_id": 10,
              %s
              "payments_in": [
                {
                  "additional_information": {
                    "payer_type": "Individual",
                    "payer_details": {
                      "address_line_1": "10 Sample Street",
                      "postcode": "AB1 2CD",
                      "individual": {
                        "forenames": "Jane",
                        "surname": "Doe"
                      }
                    }
                  },
                  "payment_details": {
                    "amount": 12.34,
                    "method": "Notes & Coins",
                    "destination_type": "%s",
                    "allocation_type": "FULL",
                    "additional_information": "Defendant"
                  }
                }
              ]
            }
            """.formatted(topLevelAdditionalInformation, destinationType);
    }
}
