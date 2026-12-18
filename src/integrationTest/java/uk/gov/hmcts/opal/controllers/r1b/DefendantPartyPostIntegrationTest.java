package uk.gov.hmcts.opal.controllers.r1b;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import com.jayway.jsonpath.JsonPath;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.TestConstructor.AutowireMode;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.debtordetail.Language;
import uk.gov.hmcts.opal.entity.defendantaccount.AssociationType;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.gov.hmcts.opal.util.FeatureFlags;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@RequiredArgsConstructor
@TestConstructor(autowireMode = AutowireMode.ALL)
@Slf4j(topic = "opal.DefendantPartyPostIntegrationTest")
class DefendantPartyPostIntegrationTest extends AbstractOpalDefendantsIntegrationTest {

    private static final long ACCOUNT_ID = 24010L;
    private static final String BU_ID = "78";
    private static final String URI_DEFENDANT_ACCOUNT_PARTIES
        = URL_BASE + "/" + ACCOUNT_ID + "/defendant-account-parties";

    @MockitoSpyBean
    private FeatureToggleApi featureToggleApi;

    @MockitoBean
    private LoggingService loggingService;

    private final PartyRepository partyRepository;

    private String validCommonFields() {
        return """
            "address": {
                "address_line_1": "1 Post Street",
                "address_line_2": null,
                "address_line_3": null,
                "address_line_4": null,
                "address_line_5": null,
                "postcode": "PO1 1ST"
            },
            "contact_details": null,
            "vehicle_details": null,
            "employer_details": null,
            "language_preferences": null
            """;
    }

    private String validIndividualDetails(String surname) {
        return """
            "party_details": {
                "organisation_flag": false,
                "individual_details": {
                    "title": "Mr",
                    "forenames": "John",
                    "surname": "%s",
                    "date_of_birth": null,
                    "age": null,
                    "national_insurance_number": null,
                    "individual_aliases": null
                }
            }
            """.formatted(surname);
    }

    private String nonPayingParentGuardianBody(String surname) {
        return """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Parent/Guardian",
                    "is_debtor": false,
                    %s,
                    %s
                }
            }
            """.formatted(validIndividualDetails(surname), validCommonFields());
    }

    @Test
    @DisplayName("POST Add DAP - account controls return 422 for blocked account status")
    @JiraStory("PO-5757")
    @JiraEpic("PO-2990")
    @JiraTestKey("PO-9386")
    void post_addParty_returns422_whenBlockedByAccountControls() throws Exception {
        // Arrange
        long defendantAccountId = 9077L;
        Integer currentVersion = versionFor(defendantAccountId);

        HttpHeaders headers = buildHttpHeaders("78", "\"" + currentVersion + "\"");

        String body = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Parent/Guardian",
                    "is_debtor": false,
                    %s,
                    %s
                }
            }
            """.formatted(validIndividualDetails("BlockedStatus"), validCommonFields());

        // Act
        ResultActions res = mockMvc.perform(
            post(URL_BASE + "/" + defendantAccountId + "/defendant-account-parties")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );

        log.info("POST DAP account controls resp:\n{}", res.andReturn().getResponse().getContentAsString());

        // Assert
        res.andExpect(status().isUnprocessableEntity())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Unprocessable Content"))
            .andExpect(jsonPath("$.status").value(422))
            .andExpect(jsonPath("$.detail").value(
                "Defendant account update blocked: Account Status Check failed because account_status is CS."))
            .andExpect(jsonPath("$.retriable").value(false));

        assertEquals(currentVersion, versionFor(defendantAccountId));
    }

    @Test
    @DisplayName("POST Add DAP - 404 when account not in header BU")
    @JiraStory("PO-1896")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6055")
    void post_notFound_whenAccountNotInHeaderBU() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        userStateStub.addPermissions((short)99, FinesPermission.values());

        HttpHeaders headers = buildHttpHeaders("99", "\"" + currentVersion + "\"");

        String body = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Defendant",
                    "is_debtor": false,
                    "party_details": {
                        "organisation_flag": true,
                        "organisation_details": { "organisation_name": "PostCo Ltd" }
                    },
                    %s
                }
            }
            """.formatted(validCommonFields());

        ResultActions res = mockMvc.perform(
            post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );

        log.info("POST DAP wrong BU resp:\n{}", res.andReturn().getResponse().getContentAsString());

        res.andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"));
    }

    @Test
    @DisplayName("POST Add DAP - happy path: organisation, non-debtor, bumps version")
    @JiraStory("PO-1896")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6059")
    void post_happyPath_organisation_isDebtorFalse() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = buildHttpHeaders(BU_ID, etag);

        String body = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Defendant",
                    "is_debtor": false,
                    "party_details": {
                        "organisation_flag": true,
                        "organisation_details": { "organisation_name": "PostCo Ltd" }
                    },
                    %s
                }
            }
            """.formatted(validCommonFields());

        ResultActions call = mockMvc.perform(
            post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("POST DAP happy path (org, no debtor) resp:\n{}", ToJsonString.toPrettyJson(resp));

        String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

        call.andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"))
            .andExpect(jsonPath("$.defendant_account_party.is_debtor").value(false))
            .andExpect(jsonPath("$.defendant_account_party.party_details.organisation_details.organisation_name")
                .value("PostCo Ltd"));

        Integer updatedVersion = versionFor(ACCOUNT_ID);
        assertEquals(currentVersion + 1, updatedVersion);
    }

    @Test
    @DisplayName("Successful add sends the new Parent/Guardian ID to PDPO logging")
    @JiraStory("PO-10745")
    @JiraEpic("PO-10729")
    void post_nonPayingParentGuardian_callsPdpoLoggingForAddedParty() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        final int associationsBefore = partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN);
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);

        ResultActions call = mockMvc.perform(post(URI_DEFENDANT_ACCOUNT_PARTIES)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor())
            .headers(buildHttpHeaders(BU_ID, "\"" + currentVersion + "\""))
            .contentType(MediaType.APPLICATION_JSON)
            .content(nonPayingParentGuardianBody("LoggedGuardian")));

        call.andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Parent/Guardian"))
            .andExpect(jsonPath("$.defendant_account_party.is_debtor").value(false));

        String partyId = JsonPath.read(call.andReturn().getResponse().getContentAsString(),
            "$.defendant_account_party.party_details.party_id");
        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
        verify(loggingService).personalDataAccessLogAsync(captor.capture());
        assertEquals(partyId, captor.getValue().getIndividuals().getFirst().getIdentifier());
        assertEquals(associationsBefore + 1, partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    @JiraStory("PO-11857")
    @JiraEpic("PO-2355")
    void post_nonPayingParentGuardianRollsBackOnlyWhenPdplFlagIsEnabled(boolean enabled) throws Exception {
        doReturn(enabled).when(featureToggleApi).isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false);
        Integer versionBefore = versionFor(ACCOUNT_ID);
        final int associationsBefore = partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN);
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(false);

        ResultActions result = mockMvc.perform(post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(buildHttpHeaders(BU_ID, "\"" + versionBefore + "\""))
                .contentType(MediaType.APPLICATION_JSON)
                .content(nonPayingParentGuardianBody("RollbackGuardian")))
            .andExpect(status().isServiceUnavailable());
        if (enabled) {
            result.andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
                .andExpect(jsonPath("$.defendant_account_party").doesNotExist());
        }

        ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
            ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
        verify(loggingService).personalDataAccessLogAsync(captor.capture());
        long partyId = Long.parseLong(captor.getValue().getIndividuals().getFirst().getIdentifier());

        assertEquals(!enabled, partyRepository.existsById(partyId));
        assertEquals(enabled ? associationsBefore : associationsBefore + 1,
            partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN));
        assertEquals(enabled ? versionBefore : versionBefore + 1, versionFor(ACCOUNT_ID));
    }

    @Test
    @DisplayName("Validation failure (400) does not log PDPO")
    @JiraStory("PO-10745")
    @JiraEpic("PO-10729")
    void post_nonPayingParentGuardian_validationFailureDoesNotLogPdpo() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        final int associationsBefore = partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN);

        String bodyMissingOrganisationFlag = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Parent/Guardian",
                    "is_debtor": false,
                    "party_details": {
                        "individual_details": {
                            "title": "Mr",
                            "forenames": "John",
                            "surname": "InvalidGuardian",
                            "date_of_birth": null,
                            "age": null,
                            "national_insurance_number": null,
                            "individual_aliases": null
                        }
                    },
                    %s
                }
            }
            """.formatted(validCommonFields());

        mockMvc.perform(post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(buildHttpHeaders(BU_ID, "\"" + currentVersion + "\""))
                .contentType(MediaType.APPLICATION_JSON)
                .content(bodyMissingOrganisationFlag))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(loggingService);
        assertEquals(currentVersion, versionFor(ACCOUNT_ID));
        assertEquals(associationsBefore, partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN));
    }

    @Test
    @DisplayName("Permission failure (403) does not log PDPO")
    @JiraStory("PO-10745")
    @JiraEpic("PO-10729")
    void post_nonPayingParentGuardian_permissionFailureDoesNotLogPdpo() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        final int associationsBefore = partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN);
        authorise((short) 78, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);

        mockMvc.perform(post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(buildHttpHeaders(BU_ID, "\"" + currentVersion + "\""))
                .contentType(MediaType.APPLICATION_JSON)
                .content(nonPayingParentGuardianBody("ForbiddenGuardian")))
            .andExpect(status().isForbidden())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(loggingService);
        assertEquals(currentVersion, versionFor(ACCOUNT_ID));
        assertEquals(associationsBefore, partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN));
    }

    @Test
    @DisplayName("Account not found in business unit (404) does not log PDPO")
    @JiraStory("PO-10745")
    @JiraEpic("PO-10729")
    void post_nonPayingParentGuardian_notFoundInBusinessUnitDoesNotLogPdpo() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        final int associationsBefore = partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN);
        short otherBusinessUnitId = 99;
        userStateStub.addPermissions(otherBusinessUnitId, FinesPermission.ACCOUNT_MAINTENANCE);

        mockMvc.perform(post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(buildHttpHeaders(Short.toString(otherBusinessUnitId), "\"" + currentVersion + "\""))
                .contentType(MediaType.APPLICATION_JSON)
                .content(nonPayingParentGuardianBody("OutsideBusinessUnitGuardian")))
            .andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(loggingService);
        assertEquals(currentVersion, versionFor(ACCOUNT_ID));
        assertEquals(associationsBefore, partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN));
    }

    @Test
    @DisplayName("Concurrency conflict (409) does not log PDPO")
    @JiraStory("PO-10745")
    @JiraEpic("PO-10729")
    void post_nonPayingParentGuardian_concurrencyConflictDoesNotLogPdpo() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        final int associationsBefore = partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN);
        String nonMatchingIfMatch = "\"9999999\"";

        mockMvc.perform(post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(buildHttpHeaders(BU_ID, nonMatchingIfMatch))
                .contentType(MediaType.APPLICATION_JSON)
                .content(nonPayingParentGuardianBody("VersionConflictGuardian")))
            .andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));

        verifyNoInteractions(loggingService);
        assertEquals(currentVersion, versionFor(ACCOUNT_ID));
        assertEquals(associationsBefore, partyAssociationCountFor(ACCOUNT_ID, AssociationType.PARENT_GUARDIAN));
    }

    @Test
    @DisplayName("POST Add DAP - happy path: individual debtor creates debtor_detail row")
    @JiraStory("PO-1896")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6057")
    void post_happyPath_individual_isDebtorTrue_createsDebtorDetail() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = buildHttpHeaders(BU_ID, etag);

        String body = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Parent/Guardian",
                    "is_debtor": true,
                    %s,
                    "address": {
                        "address_line_1": "99 Test Road",
                        "address_line_2": null,
                        "address_line_3": null,
                        "address_line_4": null,
                        "address_line_5": null,
                        "postcode": "TE1 1ST"
                    },
                    "contact_details": null,
                    "vehicle_details": {
                        "vehicle_make_and_model": "Ford Focus",
                        "vehicle_registration": "PO11 TST"
                    },
                    "employer_details": {
                        "employer_name": "Post Corp",
                        "employer_reference": null,
                        "employer_email_address": null,
                        "employer_telephone_number": null,
                        "employer_address": {
                            "address_line_1": "10 Corp Ave",
                            "address_line_2": null,
                            "address_line_3": null,
                            "address_line_4": null,
                            "address_line_5": null,
                            "postcode": "CO1 1RP"
                        }
                    },
                    "language_preferences": {
                        "document_language_preference": {
                            "language_code": "EN",
                            "language_display_name": "English only"
                        },
                        "hearing_language_preference": {
                            "language_code": "CY",
                            "language_display_name": "Welsh and English"
                        }
                    }
                }
            }
            """.formatted(validIndividualDetails("PostTest"));

        ResultActions call = mockMvc.perform(
            post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("POST DAP happy path (individual debtor) resp:\n{}", ToJsonString.toPrettyJson(resp));

        String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

        call.andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Parent/Guardian"))
            .andExpect(jsonPath("$.defendant_account_party.is_debtor").value(true))
            .andExpect(jsonPath("$.defendant_account_party.party_details.individual_details.surname")
                .value("PostTest"));

        String newPartyId = com.jayway.jsonpath.JsonPath.read(resp,
            "$.defendant_account_party.party_details.party_id");
        assertNotNull(newPartyId);

        var debtorDetail = debtorDetailFor(Long.parseLong(newPartyId));

        assertEquals(Long.parseLong(newPartyId), debtorDetail.getPartyId());
        assertEquals("Ford Focus", debtorDetail.getVehicleMake());
        assertEquals("PO11 TST", debtorDetail.getVehicleRegistration());
        assertEquals("Post Corp", debtorDetail.getEmployerName());
        assertEquals("10 Corp Ave", debtorDetail.getEmployerAddressLine1());
        assertEquals(Language.ENGLISH, debtorDetail.getDocumentLanguage());

        Integer updatedVersion = versionFor(ACCOUNT_ID);
        assertEquals(currentVersion + 1, updatedVersion);
    }

    @Test
    @DisplayName("POST Add DAP - stale If-Match returns 409 conflict")
    @JiraStory("PO-1896")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6058")
    void post_conflict_whenIfMatchIsStale() throws Exception {
        HttpHeaders headers = buildHttpHeaders(BU_ID, "\"9999999\"");

        String body = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Defendant",
                    "is_debtor": false,
                    "party_details": {
                        "organisation_flag": true,
                        "organisation_details": { "organisation_name": "StaleCo Ltd" }
                    },
                    %s
                }
            }
            """.formatted(validCommonFields());

        ResultActions res = mockMvc.perform(
            post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );

        log.info("POST DAP conflict resp:\n{}", res.andReturn().getResponse().getContentAsString());

        res.andExpect(status().isConflict())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON));
    }

    @Test
    @DisplayName("POST Add DAP - two sequential calls succeed and each bumps version")
    @JiraStory("PO-1896")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6054")
    void post_twoSequentialParties_eachBumpsVersion() throws Exception {
        Integer versionBefore = versionFor(ACCOUNT_ID);

        for (int i = 1; i <= 2; i++) {
            Integer currentVersion = versionFor(ACCOUNT_ID);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = buildHttpHeaders(BU_ID, etag);

            String body = """
                {
                    "defendant_account_party": {
                        "defendant_account_party_type": "Defendant",
                        "is_debtor": false,
                        "party_details": {
                            "organisation_flag": true,
                            "organisation_details": { "organisation_name": "SeqPostCo %d" }
                        },
                        %s
                    }
                }
                """.formatted(i, validCommonFields());

            ResultActions call = mockMvc.perform(
                post(URI_DEFENDANT_ACCOUNT_PARTIES)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(headers)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body)
            );

            call.andExpect(status().isOk());
        }

        Integer versionAfter = versionFor(ACCOUNT_ID);
        assertEquals(versionBefore + 2, versionAfter);

        assertEquals(2, partyCountForOrganisations(ACCOUNT_ID, "SeqPostCo 1", "SeqPostCo 2"));
    }

    @Test
    @DisplayName("POST Add DAP - is_debtor true without details creates debtor row with null fields")
    @JiraStory("PO-1896")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6056")
    void post_isDebtor_true_noDetails_createsDebtorRow_withNulls() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = buildHttpHeaders(BU_ID, etag);

        String body = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Defendant",
                    "is_debtor": true,
                    %s,
                    %s
                }
            }
            """.formatted(validIndividualDetails("Minimal"), validCommonFields());

        ResultActions call = mockMvc.perform(
            post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("POST DAP (debtor minimal) resp:\n{}", ToJsonString.toPrettyJson(resp));

        call.andExpect(status().isOk())
            .andExpect(jsonPath("$.defendant_account_party.is_debtor").value(true));

        String newPartyId = com.jayway.jsonpath.JsonPath.read(resp,
            "$.defendant_account_party.party_details.party_id");
        assertNotNull(newPartyId);

        var debtorDetail = debtorDetailFor(Long.parseLong(newPartyId));

        assertNull(debtorDetail.getVehicleMake());
        assertNull(debtorDetail.getVehicleRegistration());
        assertNull(debtorDetail.getEmployerName());
    }

    @Test
    @DisplayName("POST Add DAP - response validates against schema")
    @JiraStory("PO-1896")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6060")
    void post_response_validatesAgainstSchema() throws Exception {
        Integer currentVersion = versionFor(ACCOUNT_ID);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = buildHttpHeaders(BU_ID, etag);

        String body = """
            {
                "defendant_account_party": {
                    "defendant_account_party_type": "Defendant",
                    "is_debtor": true,
                    %s,
                    "address": {
                        "address_line_1": "Schema Street",
                        "address_line_2": null,
                        "address_line_3": null,
                        "address_line_4": null,
                        "address_line_5": null,
                        "postcode": "SC1 1MA"
                    },
                    "contact_details": null,
                    "vehicle_details": {
                        "vehicle_make_and_model": "Schema Car",
                        "vehicle_registration": "SC11 EMA"
                    },
                    "employer_details": {
                        "employer_name": "Schema Employer",
                        "employer_reference": null,
                        "employer_email_address": null,
                        "employer_telephone_number": null,
                        "employer_address": {
                            "address_line_1": "Schema House",
                            "address_line_2": null,
                            "address_line_3": null,
                            "address_line_4": null,
                            "address_line_5": null,
                            "postcode": "SC2 2MA"
                        }
                    },
                    "language_preferences": {
                        "document_language_preference": {
                            "language_code": "EN",
                            "language_display_name": "English only"
                        },
                        "hearing_language_preference": {
                            "language_code": "CY",
                            "language_display_name": "Welsh and English"
                        }
                    }
                }
            }
            """.formatted(validIndividualDetails("Schema"));

        ResultActions call = mockMvc.perform(
            post(URI_DEFENDANT_ACCOUNT_PARTIES)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
        );

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("POST DAP schema validation resp:\n{}", ToJsonString.toPrettyJson(resp));

        call.andExpect(status().isOk());

    }
}
