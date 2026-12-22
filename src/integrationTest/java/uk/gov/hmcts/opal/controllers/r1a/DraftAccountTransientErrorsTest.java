package uk.gov.hmcts.opal.controllers.r1a;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.entity.draft.DraftAccountStatus.SUBMITTED;

import jakarta.persistence.QueryTimeoutException;
import java.net.ConnectException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.postgresql.util.PSQLException;
import org.postgresql.util.PSQLState;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import uk.gov.hmcts.opal.common.controllers.advice.OpalGlobalExceptionHandler;
import uk.gov.hmcts.opal.common.launchdarkly.FeatureToggleAspect;
import uk.gov.hmcts.opal.common.user.authentication.exception.CommonGlobalExceptionHandler;
import uk.gov.hmcts.opal.config.WebConfig;
import uk.gov.hmcts.opal.controllers.AbstractWebMvcIntegrationTest;
import uk.gov.hmcts.opal.controllers.DraftAccountController;
import uk.gov.hmcts.opal.dto.DraftAccountResponseDto;
import uk.gov.hmcts.opal.entity.draft.DraftAccountType;
import uk.gov.hmcts.opal.release.Release1AEnabled;
import uk.gov.hmcts.opal.service.DraftAccountService;
import uk.gov.hmcts.opal.service.opal.JsonSchemaValidationService;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration"})
@WebMvcTest(
    controllers = DraftAccountController.class,
    excludeFilters = @Filter(
        type = FilterType.ASSIGNABLE_TYPE,
        classes = {CommonGlobalExceptionHandler.class, FeatureToggleAspect.class}
    )
)
@Import({DraftAccountController.class, JsonSchemaValidationService.class, OpalGlobalExceptionHandler.class,
    WebConfig.class})
@DisplayName("DraftAccountController Transient Errors Integration Tests")
@Tag("ExtendedTest")
class DraftAccountTransientErrorsTest extends AbstractWebMvcIntegrationTest implements Release1AEnabled {

    private static final String URL_BASE = "/draft-accounts";

    private static final short BU_ID = 7;

    @MockitoBean
    DraftAccountService draftAccountService;

    @Test
    @DisplayName("Update draft account - Should return 406 Not Acceptable [@PO-973, @PO-747]")
    @JiraStory("PO-973")
    @JiraStory("PO-747")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5880")
    void testUpdateDraftAccount_trap406Response() throws Exception {
        DraftAccountResponseDto dto = DraftAccountResponseDto.builder()
            .draftAccountId(1L)
            .businessUnitId(BU_ID)
            .submittedBy("Test")
            .accountType(DraftAccountType.FINE)
            .accountStatus(SUBMITTED)
            .account(validAccountJson())
            .timelineData(validTimelineDataJson())
            .build();
        when(draftAccountService.updateDraftAccount(any(), any(), any())).thenReturn(dto);
        shouldReturn406WhenResponseContentTypeNotSupported(
            patch(URL_BASE + "/1").contentType(MediaType.APPLICATION_JSON).content(validUpdateRequestBody())
        );
    }

    @Test
    @DisplayName("Update draft account - Should return 408 [@PO-2117] ")
    @JiraStory("PO-2117")
    @JiraEpic("PO-2220")
    @JiraTestKey("PO-5882")
    void testUpdateDraftAccount_trap408Response() throws Exception {
        when(draftAccountService.updateDraftAccount(any(), any(), any())).thenThrow(new QueryTimeoutException());

        mockMvc.perform(patch(URL_BASE + "/1")
                .header("Authorization", "Bearer some_value")
                .header("If-Match", "0")
                .contentType(MediaType.APPLICATION_JSON)
                .content(validUpdateRequestBody()))
            .andExpect(status().isRequestTimeout())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(content().json("""
                {
                    "title": "Request Timeout",
                    "detail": "The request did not receive a response from the database within the timeout period",
                    "status": 408,
                    "type": "https://hmcts.gov.uk/problems/query-timeout",
                    "retriable": true
                }"""));
    }

    @Test
    @DisplayName("Post draft account - Should return 406 Not Acceptable [@PO-973, @PO-691]")
    @JiraStory("PO-973")
    @JiraStory("PO-691")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5876")
    void testPostDraftAccount_trap406Response() throws Exception {
        String validRequestBody = validCreateRequestBody();
        shouldReturn406WhenResponseContentTypeNotSupported(
            post(URL_BASE).contentType(MediaType.APPLICATION_JSON).content(validRequestBody));
    }

    @Test
    @JiraStory("PO-973")
    @JiraStory("PO-690")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5885")
    void testGetDraftAccountById_trap503Response() throws Exception {
        when(draftAccountService.getDraftAccount(1L)).thenAnswer(invocation -> {
            throw new PSQLException("Connection refused", PSQLState.CONNECTION_FAILURE, new ConnectException());
        });

        mockMvc.perform(get(URL_BASE + "/1").header("Authorization", "Bearer some_value"))
            .andExpect(status().isServiceUnavailable())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(content().json("""
            {
                "title": "Service Unavailable",
                "detail": "Opal database is currently unavailable",
                "status": 503,
                "type": "https://hmcts.gov.uk/problems/database-unavailable"
            }"""));
    }

    @Test
    @DisplayName("Get draft account summaries - Should return 406 Not Acceptable [@PO-973, @PO-647]")
    @JiraStory("PO-973")
    @JiraStory("PO-647")
    @JiraEpic("PO-2219")
    @JiraTestKey("PO-5883")
    void testGetDraftAccountsSummaries_trap406Response() throws Exception {
        shouldReturn406WhenResponseContentTypeNotSupported(get(URL_BASE));
    }

    private void shouldReturn406WhenResponseContentTypeNotSupported(MockHttpServletRequestBuilder request)
        throws Exception {

        mockMvc.perform(request.header("Authorization", "Bearer some_value").accept(MediaType.APPLICATION_XML))
            .andExpect(status().isNotAcceptable());
    }

    private static String validCreateRequestBody() {
        return """
            {
              "business_unit_id": 77,
              "account": {
              "account_type": "Fine",
              "defendant_type": "Adult",
              "originator_name": "Police Force",
              "originator_id": "12345",
              "originator_type": "NEW",
              "enforcement_court_id": 101,
              "collection_order_made": true,
              "collection_order_made_today": false,
              "payment_card_request": true,
              "account_sentence_date": "2023-12-01",
              "defendant": {
                "company_flag": false,
                "title": "Mr",
                "surname": "LNAME",
                "forenames": "John",
                "dob": "1985-04-15",
                "address_line_1": "123 Elm Street",
                "address_line_2": "Suite 45",
                "post_code": "AB1 2CD",
                "telephone_number_home": "0123456789",
                "telephone_number_mobile": "07712345678",
                "email_address_1": "john.doe@example.com",
                "national_insurance_number": "AB123456C",
                "nationality_1": "British",
                "occupation": "Engineer",
                "debtor_detail": {
                  "document_language": "EN",
                  "hearing_language": "EN",
                  "vehicle_make": "Toyota",
                  "vehicle_registration_mark": "ABC123",
                  "aliases": [
                    {
                      "alias_forenames": "Jon",
                      "alias_surname": "Smith"
                    }
                  ]
                }
              },
              "offences": [
                {
                  "date_of_sentence": "2023-11-15",
                  "imposing_court_id": 202,
                  "offence_id": 1234,
                  "impositions": [
                    {
                      "result_id": "1",
                      "amount_imposed": 500.00,
                      "amount_paid": 200.00,
                      "major_creditor_id": 999
                    }
                  ]
                }
              ],
              "payment_terms": {
                "payment_terms_type_code": "P",
                "effective_date": "2023-11-01",
                "instalment_period": "M",
                "lump_sum_amount": 1000.00,
                "instalment_amount": 200.00,
                "default_days_in_jail": 5
              },
              "account_notes": [
                {
                  "account_note_serial": 1,
                  "account_note_text": "Defendant requested an installment plan.",
                  "note_type": "AC"
                }
              ]
            }
            ,
              "account_type": "Fine",
              "account_status": "Submitted"
            }""";
    }

    private static String validUpdateRequestBody() {
        return "{\n"
            + "    \"account_status\": \"Publishing Pending\",\n"
            + "    \"business_unit_id\": 5\n"
            + "}";
    }

    private static String validTimelineDataJson() {
        return """
            [
                {
                    "username": "johndoe123",
                    "status": "Active",
                    "status_date": "2023-11-01",
                    "reason_text": "Account successfully activated after review."
                },
                {
                    "username": "janedoe456",
                    "status": "Pending",
                    "status_date": "2023-12-05",
                    "reason_text": "Awaiting additional documentation for verification."
                },
                {
                    "username": "mikebrown789",
                    "status": "Suspended",
                    "status_date": "2023-10-15",
                    "reason_text": "Violation of terms of service."
                }
            ]""";
    }

    private static String validAccountJson() {
        return """
            {
              "account_type": "Fine",
              "defendant_type": "Adult",
              "originator_name": "Police Force",
              "originator_id": "12345",
              "enforcement_court_id": 101,
              "collection_order_made": true,
              "collection_order_made_today": false,
              "payment_card_request": true,
              "account_sentence_date": "2023-12-01",
              "defendant": {
                "company_flag": true,
                "company_name": "company",
                "dob": "1985-04-15",
                "address_line_1": "123 Elm Street",
                "address_line_2": "Suite 45",
                "post_code": "AB1 2CD",
                "telephone_number_home": "0123456789",
                "telephone_number_mobile": "07712345678",
                "email_address_1": "john.doe@example.com",
                "national_insurance_number": "AB123456C",
                "nationality_1": "British",
                "occupation": "Engineer",
                "debtor_detail": {
                  "document_language": "EN",
                  "hearing_language": "EN",
                  "vehicle_make": "Toyota",
                  "vehicle_registration_mark": "ABC123",
                  "aliases": [
                    {
                      "alias_forenames": "Jon",
                      "alias_surname": "Smith"
                    }
                  ]
                }
              },
              "offences": [
                {
                  "date_of_sentence": "2023-11-15",
                  "imposing_court_id": 202,
                  "offence_id": 1234,
                  "impositions": [
                    {
                      "result_id": "1",
                      "amount_imposed": 500.00,
                      "amount_paid": 200.00,
                      "major_creditor_id": 999
                    }
                  ]
                }
              ],
              "payment_terms": {
                "payment_terms_type_code": "P",
                "effective_date": "2023-11-01",
                "instalment_period": "M",
                "lump_sum_amount": 1000.00,
                "instalment_amount": 200.00,
                "default_days_in_jail": 5
              },
              "account_notes": [
                {
                  "account_note_serial": 1,
                  "account_note_text": "Defendant requested an installment plan.",
                  "note_type": "AC"
                }
              ]
            }""";
    }
}
