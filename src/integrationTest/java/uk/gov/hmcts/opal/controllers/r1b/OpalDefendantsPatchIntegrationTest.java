package uk.gov.hmcts.opal.controllers.r1b;


import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static uk.gov.hmcts.opal.controllers.shared.util.OpenApiContractAssertions.assertGet200JsonResponseMatchesBundledSpec;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.OpalEnforcerEntity;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaEntity;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaType;
import uk.gov.hmcts.opal.repository.LocalJusticeAreaLegacyRepository;
import uk.gov.hmcts.opal.repository.OpalEnforcerRepository;
import uk.gov.hmcts.opal.repository.OpalLocalJusticeAreaRepository;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@Slf4j(topic = "opal.OpalDefendantsPatchIntegrationTest")
class OpalDefendantsPatchIntegrationTest extends AbstractOpalDefendantsIntegrationTest {

    @Autowired
    private OpalEnforcerRepository opalEnforcerRepository;

    @Autowired
    private OpalLocalJusticeAreaRepository opalLocalJusticeAreaRepository;

    @Autowired
    private LocalJusticeAreaLegacyRepository localJusticeAreaLegacyRepository;

    @Test
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @Transactional
    @DisplayName("Opal override without an LJA is readable in status and at-a-glance")
    void enforcerOnlyOverrideIsReadableInEnforcementStatusAndAtAGlance() throws Exception {
        doNothing().when(loggingService).logAtAGlance(any(), any());
        opalEnforcerRepository.saveAndFlush(OpalEnforcerEntity.builder()
            .enforcerCode((short) 32022).name("National enforcer without LJA").build());
        var headers = authorisedHeaders(userStateStub.getBearerToken(), "78", "\"" + versionFor(77L) + "\"");
        mockMvc.perform(patch(URL_BASE + "/77").headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON).content("""
                    {"enforcement_override": {
                      "enforcement_override_result": {"enforcement_override_result_id": "FWEC"},
                      "enforcer": {"enforcer_code": 32022}
                    }}
                    """))
            .andExpect(status().isOk());

        mockMvc.perform(get(URL_BASE + "/77/enforcement-status")
                .header("Authorization", userStateStub.getBearerToken())
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enforcement_override.enforcer.enforcer_code").value(32022))
            .andExpect(jsonPath("$.enforcement_override.enforcer.enforcer_name")
                .value("National enforcer without LJA"))
            .andExpect(jsonPath("$.enforcement_override.enforcer.enforcer_id").doesNotExist());

        String response = mockMvc.perform(get(URL_BASE + "/77/at-a-glance")
                .header("Authorization", userStateStub.getBearerToken())
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcer.enforcer_code").value(32022))
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcer.enforcer_name")
                .value("National enforcer without LJA"))
            .andExpect(jsonPath("$.enforcement_status.enforcement_override.enforcer.enforcer_id").doesNotExist())
            .andReturn().getResponse().getContentAsString();
        assertGet200JsonResponseMatchesBundledSpec(objectMapper.readTree(response),
            "/defendant-accounts/{id}/at-a-glance");
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - account controls return 422 for protected field change")
    @JiraStory("PO-5757")
    @JiraEpic("PO-2990")
    @JiraTestKey("PO-9445")
    void patch_updateProtectedField_returns422_whenBlockedByAccountControls() throws Exception {
        // Arrange
        long defendantAccountId = 9077L;
        Integer currentVersion = versionFor(defendantAccountId);
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"" + currentVersion + "\"");

        // Act
        ResultActions result = mockMvc.perform(
            patch(URL_BASE + "/9077")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {
                      "collection_order": {
                        "collection_order_flag": false
                      }
                    }
                    """));

        log.info(":patch_updateProtectedField_accountControls body:\n{}",
                 ToJsonString.toPrettyJson(result.andReturn().getResponse().getContentAsString()));

        // Assert
        result.andExpect(status().isUnprocessableEntity())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Unprocessable Content"))
            .andExpect(jsonPath("$.status").value(422))
            .andExpect(jsonPath("$.detail").value(
                "Defendant account update blocked: Account Status Check failed because account_status is CS."))
            .andExpect(jsonPath("$.retriable").value(false));

        assertEquals(currentVersion, versionFor(defendantAccountId));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Happy Path [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6027")
    void opalUpdateDefendantAccount_Happy() throws Exception {
        Integer currentVersion = versionFor(77L);
        HttpHeaders headers = authorisedHeaders("some_value", "78", "\"" + currentVersion + "\"");

        String requestJson = """
            {
              "comment_and_notes": {
                "account_comment": "hello"
              }
            }
            """;

        ResultActions a = mockMvc.perform(
            patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content(requestJson));

        String body = a.andReturn().getResponse().getContentAsString();
        String etag = a.andReturn().getResponse().getHeader("ETag");

        log.info(":opal_updateDefendantAccount_Happy body:\n{}", ToJsonString.toPrettyJson(body));
        log.info(":opal_updateDefendantAccount_Happy ETag: {}", etag);

        a.andExpect(status().isOk()).andExpect(header().exists("ETag"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));

        assertNotNull(etag, "ETag must be present");
        assertTrue(etag.matches("^\"\\d+\"$"), "ETag should be a quoted number");
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - If-Match Mismatch [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6030")
    void patch_conflict_whenIfMatchDoesNotMatch() throws Exception {
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"999\"");

        ResultActions a = mockMvc.perform(
            patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content(commentAndNotesPayload("no change")));

        String body = a.andReturn().getResponse().getContentAsString();
        log.info(":patch_conflict_whenIfMatchDoesNotMatch response body:\n{}", body);

        a.andExpect(status().isConflict()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/optimistic-locking"))
            .andExpect(jsonPath("$.title").value("Conflict")).andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Missing If-Match [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6025")
    void patch_badRequest_whenIfMatchMissing() throws Exception {
        HttpHeaders headers = authorisedHeaders("good_token", "78", null);

        ResultActions a = mockMvc.perform(
            patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content(commentAndNotesPayload("hello")));

        String body = a.andReturn().getResponse().getContentAsString();
        log.info(":patch_conflict_whenIfMatchMissing body:\n{}", body);

        a.andExpect(status().isConflict()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type",
                org.hamcrest.Matchers.anyOf(is("https://hmcts.gov.uk/problems/resource-conflict"),
                    is("https://hmcts.gov.uk/problems/optimistic-locking"))));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Forbidden when user lacks permission [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6029")
    void patch_forbidden_whenUserLacksAccountMaintenance() throws Exception {
        userStateStub.setupWithNoPermissions();
        HttpHeaders headers = authorisedHeaders("token_without_perm", "78", "\"0\"");

        mockMvc.perform(
                patch(URL_BASE + "/77")
                    .headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                    .content(commentAndNotesPayload("hello")))
            .andExpect(status().isForbidden()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/forbidden"));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Not Found (account not in BU) [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6033")
    void patch_notFound_whenAccountNotInHeaderBU() throws Exception {
        HttpHeaders headers = authorisedHeaders("good_token", "99", "\"0\"");

        ResultActions result = mockMvc.perform(
            patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content(commentAndNotesPayload("hello")));

        log.info(":patch_notFound_whenAccountNotInHeaderBU response:\n{}",
            result.andReturn().getResponse().getContentAsString());

        result.andExpect(status().isNotFound()).andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Wrong Business Unit [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6035")
    void patch_badRequest_whenMultipleGroupsProvided() throws Exception {
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"0\"");

        mockMvc.perform(patch(URL_BASE + "/77")
            .headers(headers)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                  {
                    "comment_and_notes":{"account_comment":"x"},
                    "collection_order":{"collection_order_flag":true}
                  }
                """)).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Schema violation (multiple groups) [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6037")
    void patch_badRequest_whenTypesInvalid() throws Exception {
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"0\"");

        mockMvc.perform(patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content("""
                      {
                        "comment_and_notes": {
                          "account_comment": "Account reviewed and updated per latest case information."
                        },
                        "enforcement_override": {
                          "enforcement_override_result": {
                          "enforcement_override_result_id": "FWEC"
                          }
                        }
                      }
                    """)).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/illegal-argument"));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Update Enforcement Court [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6026")
    void patch_updatesEnforcementCourt_andValidatesResponseSchema() throws Exception {
        Integer currentVersion = versionFor(77L);
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"" + currentVersion + "\"");

        String body = """
            {
              "enforcement_court": {
                "court_id": 100,
                "court_name": "Central Magistrates"
              }
            }
            """;

        ResultActions a = mockMvc.perform(
            patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content(body));

        String resp = a.andReturn().getResponse().getContentAsString();
        log.info("enforcement_court update resp:\n{}", resp);

        a.andExpect(status().isOk()).andExpect(header().exists("ETag"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.id").value(77))
            .andExpect(jsonPath("$.enforcement_court.court_id").value(100));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Update Enforcement Court With Long Court Id [@PO-3667]")
    @JiraStory("PO-3667")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6032")
    void patch_updatesEnforcementCourt_withLongCourtId() throws Exception {
        Integer currentVersion = versionFor(77L);
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"" + currentVersion + "\"");

        String body = """
            {
              "enforcement_court": {
                "court_id": 780000000185
              }
            }
            """;

        mockMvc.perform(
                patch(URL_BASE + "/77")
                    .headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                    .content(body))
            .andExpect(status().isOk())
            .andExpect(header().exists("ETag"))
            .andExpect(jsonPath("$.enforcement_court.court_id").value(780000000185L));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Update Collection Order [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6022")
    void patch_updatesCollectionOrder() throws Exception {
        Integer currentVersion = versionFor(77L);
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"" + currentVersion + "\"");

        mockMvc.perform(patch(URL_BASE + "/77")
            .headers(headers)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                  {"collection_order":{"collection_order_flag":true,"collection_order_date":"2025-01-01"}}
                """)).andExpect(status().isOk()).andExpect(header().exists("ETag"));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Update Collection Order With Missing Date [@PO-3667]")
    @JiraStory("PO-3667")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6023")
    void patch_updatesCollectionOrder_whenDateMissing() throws Exception {
        Integer currentVersion = versionFor(77L);
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"" + currentVersion + "\"");

        mockMvc.perform(patch(URL_BASE + "/77")
            .headers(headers)
            .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
            .content("""
                  {"collection_order":{"collection_order_flag":true}}
                """)).andExpect(status().isOk()).andExpect(header().exists("ETag"));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Update Enforcement Override [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraTestKey("PO-6024")
    @Transactional
    @JiraStory("PO-10738")
    @JiraEpic("PO-9031")
    void patch_updatesEnforcementOverride() throws Exception {
        short opalLjaId = 32020;
        short enforcerCode = 32021;
        assertEquals(0, jdbcTemplate.queryForObject(
            "SELECT count(*) FROM enforcers_legacy WHERE enforcer_code = ?", Integer.class, enforcerCode));
        opalEnforcerRepository.saveAndFlush(OpalEnforcerEntity.builder()
            .enforcerCode(enforcerCode).name("Opal-only enforcer").build());
        assertFalse(localJusticeAreaLegacyRepository.existsById(opalLjaId));
        assertFalse(opalLocalJusticeAreaRepository.existsById(opalLjaId));
        opalLocalJusticeAreaRepository.saveAndFlush(OpalLocalJusticeAreaEntity.builder()
            .localJusticeAreaId(opalLjaId)
            .name("Opal-only LJA")
            .addressLine1("Split Street")
            .ljaType(OpalLocalJusticeAreaType.LJA)
            .build());

        Integer currentVersion = versionFor(77L);
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"" + currentVersion + "\"");

        String body = """
            {
              "enforcement_override": {
                "enforcement_override_result": {
                  "enforcement_override_result_id": "FWEC",
                  "enforcement_override_result_title": "WITNESS EXPENSES - CENTRAL FUNDS"
                },
                "enforcer": {
                  "enforcer_code": 32021,
                  "enforcer_name": "Opal-only enforcer"
                },
                "lja": {
                  "lja_id": 32020,
                  "lja_name": "Opal-only LJA"
                }
              }
            }
            """;

        ResultActions a = mockMvc.perform(
            patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content(body));

        String resp = a.andReturn().getResponse().getContentAsString();
        log.info("enforcement_override update resp:\n{}", ToJsonString.toPrettyJson(resp));

        a.andExpect(status().isOk()).andExpect(header().exists("ETag"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.id").value(77))
            .andExpect(jsonPath("$.enforcement_override.enforcement_override_result.enforcement_override_result_id")
                .value("FWEC"))
            .andExpect(jsonPath("$.enforcement_override.enforcer.enforcer_code").value(32021))
            .andExpect(jsonPath("$.enforcement_override.enforcer.enforcer_id").doesNotExist())
            .andExpect(jsonPath("$.enforcement_override.lja.lja_id").value((int) opalLjaId));
        assertEquals(enforcerCode, jdbcTemplate.queryForObject(
            "SELECT enf_override_enforcer_code FROM defendant_accounts WHERE defendant_account_id = 77",
            Short.class));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Clear Enforcement Override Enforcer/LJA [@PO-3640]")
    @JiraStory("PO-3640")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-6034")
    void patch_clearsEnforcementOverrideEnforcerAndLja_whenOmitted() throws Exception {
        Integer clearVersion = versionFor(77L);
        HttpHeaders clearHeaders = authorisedHeaders(userStateStub.getBearerToken(), "78", "\"" + clearVersion + "\"");

        ResultActions clearAction = mockMvc.perform(
            patch(URL_BASE + "/77")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(clearHeaders).contentType(MediaType.APPLICATION_JSON).content("""
                      {
                        "enforcement_override": {
                          "enforcement_override_result": { "enforcement_override_result_id": "FWEC" }
                        }
                      }
                    """));

        String clearResponse = clearAction.andReturn().getResponse().getContentAsString();
        log.info("enforcement_override clear resp:\n{}", ToJsonString.toPrettyJson(clearResponse));

        clearAction.andExpect(status().isOk())
            .andExpect(header().exists("ETag"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.id").value(77))
            .andExpect(jsonPath("$.enforcement_override.enforcement_override_result.enforcement_override_result_id")
                .value("FWEC"))
            .andExpect(jsonPath("$.enforcement_override.enforcer").value(nullValue()))
            .andExpect(jsonPath("$.enforcement_override.lja").value(nullValue()));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Remove Enforcement Override [@PO-1854]")
    @JiraStory("PO-1854")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-6028")
    void patch_clearsEnforcementOverride_whenResultEnforcerAndLjaAreNull() throws Exception {
        Integer clearVersion = versionFor(77L);
        HttpHeaders clearHeaders = authorisedHeaders(userStateStub.getBearerToken(), "78", "\"" + clearVersion + "\"");

        ResultActions clearAction = mockMvc.perform(
            patch(URL_BASE + "/77")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(clearHeaders)
                .contentType(MediaType.APPLICATION_JSON).content("""
                      {
                        "enforcement_override": {
                          "enforcement_override_result": null,
                          "enforcer": null,
                          "lja": null
                        }
                      }
                    """));

        String clearResponse = clearAction.andReturn().getResponse().getContentAsString();
        log.info("enforcement_override remove resp:\n{}", ToJsonString.toPrettyJson(clearResponse));

        clearAction.andExpect(status().isOk())
            .andExpect(header().exists("ETag"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.id").value(77))
            .andExpect(jsonPath("$.enforcement_override").value(nullValue()));
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - ETag present & Response Schema OK [@PO-1565]")
    @JiraStory("PO-1565")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6031")
    void patch_returnsETag_andResponseConformsToSchema() throws Exception {
        Integer currentVersion = versionFor(77L);
        HttpHeaders headers = authorisedHeaders("good_token", "78", "\"" + currentVersion + "\"");

        ResultActions result = mockMvc.perform(
            patch(URL_BASE + "/77")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor()).contentType(MediaType.APPLICATION_JSON)
                .content(commentAndNotesPayload("etag test")));

        String body = result.andReturn().getResponse().getContentAsString();
        String etag = result.andReturn().getResponse().getHeader("ETag");

        log.info(":patch_returnsETag_andResponseConformsToSchema body:\n{}", ToJsonString.toPrettyJson(body));
        log.info(":patch_returnsETag_andResponseConformsToSchema ETag: {}", etag);

        result.andExpect(status().isOk()).andExpect(header().exists("ETag"))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON));

        assertNotNull(etag, "ETag must be present");
        assertTrue(etag.matches("^\"\\d+\"$"), "ETag should be a quoted number");
    }

    @Test
    @DisplayName("OPAL: PATCH Update Defendant Account - Missing required headers [@PO-2281]")
    @JiraStory("PO-2281")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6036")
    void patch_badRequest_whenMissingRequiredHeader() throws Exception {
        HttpHeaders headers = new HttpHeaders();
        mockMvc.perform(patch(URL_BASE + "/77")
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON).content("")
            ).andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/missing-header"))
            .andExpect(jsonPath("$.title").value("Missing Required Header"))
            .andExpect(jsonPath("$.detail").value("Required request header \"Business-Unit-Id\" is missing"))
            .andExpect(jsonPath("$.instance").isNotEmpty())
            .andExpect(jsonPath("$.status").value(HttpStatus.BAD_REQUEST.value()))
            .andExpect(jsonPath("$.retriable").value(false));
    }

    @ParameterizedTest
    @JiraStory("PO-12567")
    @JiraEpic("PO-10229")
    @ValueSource(strings = {"{\"enforcer_id\":780000000021}", "{\"enforcer_code\":32767}"})
    @DisplayName("Opal override rejects invalid identifiers without changing the account")
    void invalidOverrideEnforcerReturns400WithoutChangingAccount(String enforcer) throws Exception {
        var before = jdbcTemplate.queryForMap("""
            SELECT version_number, enf_override_enforcer_code, enf_override_result_id
            FROM defendant_accounts WHERE defendant_account_id = 77
            """);
        mockMvc.perform(patch(URL_BASE + "/77")
                .headers(authorisedHeaders(userStateStub.getBearerToken(), "78", "\"" + versionFor(77L) + "\""))
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"enforcement_override\":{\"enforcer\":" + enforcer + "}}"))
            .andExpect(status().isBadRequest())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/invalid-reference-validation"));
        assertEquals(before, jdbcTemplate.queryForMap("""
            SELECT version_number, enf_override_enforcer_code, enf_override_result_id
            FROM defendant_accounts WHERE defendant_account_id = 77
            """));
    }

}
