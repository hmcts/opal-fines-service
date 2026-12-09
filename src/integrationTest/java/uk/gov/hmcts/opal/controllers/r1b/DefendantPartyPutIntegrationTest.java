package uk.gov.hmcts.opal.controllers.r1b;


import static java.util.stream.Collectors.toSet;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.ResultActions;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.AliasEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.amendment.AmendmentEntity;
import uk.gov.hmcts.opal.entity.debtordetail.DebtorDetailEntity;
import uk.gov.hmcts.opal.entity.debtordetail.Language;
import uk.gov.hmcts.opal.entity.defendantaccount.AssociationType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountPartiesEntity;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.release.Release1BEnabled;
import uk.gov.hmcts.opal.repository.PartyRepository;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ObjectNode;

@Slf4j(topic = "opal.DefendantPartyPutIntegrationTest")
class DefendantPartyPutIntegrationTest extends AbstractOpalDefendantsIntegrationTest implements Release1BEnabled {

    @Autowired
    private LoggingService loggingService;

    @Autowired
    private PartyRepository partyRepository;

    @BeforeEach
    void allowPdpoQueueing() {
        when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true);
    }

    @Nested
    @Sql(scripts = {"classpath:db/insertData/update_into_parties.sql",
        "classpath:db/insertData/prepare_pdpo_party_replacement.sql"}, executionPhase = BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:db/deleteData/delete_pdpo_guardian_debtor.sql", executionPhase = AFTER_TEST_METHOD)
    class PdpoLogging {

        @ParameterizedTest(name = "{0}")
        @MethodSource("replacementCases")
        @DisplayName("PDPO: replacement logs the actual operation and affected parties")
        @JiraStory("PO-10767")
        @JiraEpic("PO-10729")
        void replaceDefendantAccountParty_whenSuccessful_queuesExpectedPdpoLogs(ReplacementCase scenario)
            throws Exception {

            prepareParty(scenario);
            int version = versionFor(20010L);

            replaceParty(scenario, version)
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ETAG, "\"" + (version + 1) + "\""));

            ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
                ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
            verify(loggingService, times(scenario.logCount())).personalDataAccessLogAsync(captor.capture());
            PersonalDataProcessingLogDetails details = captor.getAllValues().getFirst();
            assertEquals(scenario.businessIdentifier, details.getBusinessIdentifier());
            assertEquals(scenario.category, details.getCategory());
            assertEquals(1, details.getIndividuals().size());
            assertEquals(scenario.guardian() ? "920010" : "20010", details.getIndividuals().getFirst().getIdentifier());
            assertEquals(scenario.guardian()
                    ? PdplIdentifierType.PARENT_GUARDIAN : PdplIdentifierType.DEFENDANT_ACCOUNT,
                details.getIndividuals().getFirst().getType());
            for (PersonalDataProcessingLogDetails queuedLog : captor.getAllValues()) {
                assertEquals("500000000", queuedLog.getCreatedBy().getIdentifier());
                assertEquals(PdplIdentifierType.OPAL_USER_ID, queuedLog.getCreatedBy().getType());
            }
            if (scenario.logCount() == 2) {
                PersonalDataProcessingLogDetails removal = captor.getAllValues().get(1);
                assertEquals("Remove Parent/Guardian", removal.getBusinessIdentifier());
                assertEquals(PersonalDataProcessingCategory.ERASURE, removal.getCategory());
                assertEquals(1, removal.getIndividuals().size());
                assertEquals("920010", removal.getIndividuals().getFirst().getIdentifier());
                assertEquals(PdplIdentifierType.PARENT_GUARDIAN, removal.getIndividuals().getFirst().getType());
                assertEquals(0, partyAssociationCountFor(20010L, AssociationType.PARENT_GUARDIAN));
            } else {
                assertEquals(1, partyAssociationCountFor(20010L, AssociationType.PARENT_GUARDIAN),
                    "Updates and company-to-individual conversion must preserve the guardian association");
            }
        }

        @ParameterizedTest(name = "{0}")
        @MethodSource("replacementFailures")
        @DisplayName("PDPO: rejection or exception rolls back replacement including guardian removal")
        @JiraStory("PO-10767")
        @JiraEpic("PO-10729")
        void replaceDefendantAccountParty_whenQueueFails_returns503AndRollsBack(ReplacementFailure failure)
            throws Exception {

            prepareParty(failure.replacement);
            int version = versionFor(20010L);
            final List<PartyEntity> partiesBefore = partyRepository.findAllById(List.of(20010L, 920010L));
            final List<AliasEntity> aliasesBefore = aliasesForParty(20010L);
            final List<DebtorDetailEntity> debtorBefore = debtorDetailRepository.findAllById(List.of(20010L, 920010L));
            final List<AssociationState> associationsBefore = partyAssociations();
            final List<AmendmentEntity> amendmentsBefore = defendantAccountAmendmentsFor(20010L);
            when(loggingService.personalDataAccessLogAsync(any())).thenAnswer(invocation -> {
                PersonalDataProcessingLogDetails details = invocation.getArgument(0);
                if ("Remove Parent/Guardian".equals(details.getBusinessIdentifier()) == failure.removalLog) {
                    if (failure.queueFailure == QueueFailure.EXCEPTION) {
                        throw new IllegalStateException("Queue unavailable");
                    }
                    return false;
                }
                return true;
            });

            replaceParty(failure.replacement, version)
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/pdpl-logging-unavailable"))
                .andExpect(jsonPath("$.detail").value("The personal data logging queue is currently unavailable"))
                .andExpect(jsonPath("$.retriable").value(true))
                .andExpect(jsonPath("$.defendant_account_party").doesNotExist());

            assertEquals(version, versionFor(20010L));
            assertPartiesUnchanged(partiesBefore);
            assertThat(aliasesForParty(20010L)).usingRecursiveFieldByFieldElementComparatorIgnoringFields("party")
                .containsExactlyElementsOf(aliasesBefore);
            assertEquals(debtorBefore, debtorDetailRepository.findAllById(List.of(20010L, 920010L)));
            assertEquals(associationsBefore, partyAssociations());
            assertEquals(amendmentsBefore, defendantAccountAmendmentsFor(20010L));
            verify(loggingService, times(failure.removalLog ? 2 : 1)).personalDataAccessLogAsync(any());
        }

        @Test
        @Sql(scripts = {"classpath:db/insertData/update_into_parties.sql",
            "classpath:db/insertData/prepare_pdpo_party_replacement.sql",
            "classpath:db/insertData/insert_second_pdpo_parent_guardian.sql"}, executionPhase = BEFORE_TEST_METHOD)
        @Sql(scripts = {"classpath:db/deleteData/delete_second_pdpo_parent_guardian.sql",
            "classpath:db/deleteData/delete_pdpo_guardian_debtor.sql"},
            executionPhase = AFTER_TEST_METHOD)
        @DisplayName("PDPO: conversion logs and removes every guardian association")
        @JiraStory("PO-10767")
        @JiraEpic("PO-10729")
        void replaceDefendantAccountParty_whenMultipleGuardiansExist_logsAllRemovedPartyIds() throws Exception {
            assertEquals(2, partyAssociationCountFor(20010L, AssociationType.PARENT_GUARDIAN));

            replaceParty(false, true, versionFor(20010L)).andExpect(status().isOk());

            ArgumentCaptor<PersonalDataProcessingLogDetails> captor =
                ArgumentCaptor.forClass(PersonalDataProcessingLogDetails.class);
            verify(loggingService, times(2)).personalDataAccessLogAsync(captor.capture());
            PersonalDataProcessingLogDetails removal = captor.getAllValues().get(1);
            assertEquals("Remove Parent/Guardian", removal.getBusinessIdentifier());
            assertEquals(PersonalDataProcessingCategory.ERASURE, removal.getCategory());
            assertEquals(Set.of("920010", "920020"), removal.getIndividuals().stream()
                .map(ParticipantIdentifier::getIdentifier).collect(toSet()));
            assertEquals(2, removal.getIndividuals().size());
            removal.getIndividuals().forEach(individual ->
                assertEquals(PdplIdentifierType.PARENT_GUARDIAN, individual.getType()));
            assertEquals(0, partyAssociationCountFor(20010L, AssociationType.PARENT_GUARDIAN));
        }

        @ParameterizedTest(name = "{0}")
        @EnumSource(QueueFailure.class)
        @Sql(scripts = {"classpath:db/insertData/update_into_parties.sql",
            "classpath:db/insertData/prepare_pdpo_party_replacement.sql",
            "classpath:db/insertData/insert_second_pdpo_parent_guardian.sql"}, executionPhase = BEFORE_TEST_METHOD)
        @Sql(scripts = {"classpath:db/deleteData/delete_second_pdpo_parent_guardian.sql",
            "classpath:db/deleteData/delete_pdpo_guardian_debtor.sql"},
            executionPhase = AFTER_TEST_METHOD)
        @DisplayName("PDPO: failure of the removal log restores every guardian association")
        @JiraStory("PO-10767")
        @JiraEpic("PO-10729")
        void replaceDefendantAccountParty_whenRemovalLogFails_restoresAllGuardians(QueueFailure failure)
            throws Exception {

            int version = versionFor(20010L);
            final List<AssociationState> associationsBefore = partyAssociations();
            final PartyEntity defendantBefore = partyRepository.findById(20010L).orElseThrow();
            assertEquals(2, partyAssociationCountFor(20010L, AssociationType.PARENT_GUARDIAN));
            if (failure == QueueFailure.EXCEPTION) {
                when(loggingService.personalDataAccessLogAsync(any()))
                    .thenReturn(true).thenThrow(new IllegalStateException("Queue unavailable"));
            } else {
                when(loggingService.personalDataAccessLogAsync(any())).thenReturn(true, false);
            }

            replaceParty(false, true, version).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.defendant_account_party").doesNotExist());

            assertEquals(version, versionFor(20010L));
            assertEquals(associationsBefore, partyAssociations());
            assertPartiesUnchanged(List.of(defendantBefore));
            verify(loggingService, times(2)).personalDataAccessLogAsync(any());
        }

        @Test
        @Sql(scripts = {"classpath:db/insertData/update_into_parties.sql",
            "classpath:db/insertData/prepare_pdpo_party_replacement.sql",
            "classpath:db/deleteData/delete_pdpo_parent_guardian_association.sql"}, executionPhase = BEFORE_TEST_METHOD)
        @DisplayName("PDPO: conversion without a guardian queues only the conversion log")
        @JiraStory("PO-10767")
        @JiraEpic("PO-10729")
        void replaceDefendantAccountParty_whenNoGuardianExists_doesNotLogRemoval() throws Exception {
            replaceParty(false, true, versionFor(20010L)).andExpect(status().isOk());

            verify(loggingService).personalDataAccessLogAsync(any());
        }

        @ParameterizedTest(name = "{0}")
        @CsvSource({"permission, 403", "version, 409", "not-found, 404"})
        @DisplayName("PDPO: rejected replacements do not queue success logs")
        @JiraStory("PO-10767")
        @JiraEpic("PO-10729")
        void replaceDefendantAccountParty_whenRejected_doesNotQueuePdpoLogs(String failure, int expectedStatus)
            throws Exception {
            int version = versionFor(20010L);
            if ("permission".equals(failure)) {
                authorise((short) 78, FinesPermission.SEARCH_AND_VIEW_ACCOUNTS);
            } else if ("version".equals(failure)) {
                version++;
            }

            replaceParty(false, false, version, "not-found".equals(failure) ? "99999" : "20010")
                .andExpect(status().is(expectedStatus));

            verify(loggingService, never()).personalDataAccessLogAsync(any());
        }

        @Test
        @DisplayName("PDPO: invalid request does not queue a success log")
        @JiraStory("PO-10767")
        @JiraEpic("PO-10729")
        void replaceDefendantAccountParty_whenRequestIsInvalid_doesNotQueuePdpoLogs() throws Exception {
            mockMvc.perform(put("/defendant-accounts/20010/defendant-account-parties/20010")
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .headers(authorisedHeaders(userStateStub.getBearerToken(), "78",
                        "\"" + versionFor(20010L) + "\""))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"defendant_account_party_type\": \"Unknown\"}"))
                .andExpect(status().isBadRequest());

            verify(loggingService, never()).personalDataAccessLogAsync(any());
        }

        private static Stream<ReplacementCase> replacementCases() {
            return Arrays.stream(ReplacementCase.values());
        }

        private static Stream<ReplacementFailure> replacementFailures() {
            Stream<ReplacementFailure> replacementFailures = Stream.of(ReplacementCase.INDIVIDUAL_DEFENDANT,
                    ReplacementCase.NON_PAYING_GUARDIAN, ReplacementCase.PAYING_GUARDIAN,
                    ReplacementCase.COMPANY_TO_INDIVIDUAL, ReplacementCase.INDIVIDUAL_TO_COMPANY)
                .flatMap(scenario -> Arrays.stream(QueueFailure.values())
                    .map(failure -> new ReplacementFailure(scenario, false, failure)));
            Stream<ReplacementFailure> removalFailures = Arrays.stream(QueueFailure.values())
                .map(failure -> new ReplacementFailure(ReplacementCase.INDIVIDUAL_TO_COMPANY, true, failure));
            return Stream.concat(replacementFailures, removalFailures);
        }

        private List<AssociationState> partyAssociations() {
            return defendantAccountRepository.findAllByDefendantAccountIdIn(List.of(20010L)).getFirst()
                .getParties().stream()
                .sorted(Comparator.comparing(DefendantAccountPartiesEntity::getDefendantAccountPartyId))
                .map(association -> new AssociationState(association.getDefendantAccountPartyId(),
                    association.getDefendantAccount().getDefendantAccountId(), association.getParty().getPartyId(),
                    association.getAssociationType(), association.getDebtor()))
                .toList();
        }

        private void assertPartiesUnchanged(List<PartyEntity> partiesBefore) {
            for (PartyEntity partyBefore : partiesBefore) {
                assertThat(partyRepository.findById(partyBefore.getPartyId()).orElseThrow())
                    .usingRecursiveComparison().ignoringFields("defendantAccountParties").isEqualTo(partyBefore);
            }
        }

        private void prepareParty(ReplacementCase scenario) {
            PartyEntity party = partyRepository.findById(scenario.guardian() ? 920010L : 20010L).orElseThrow();
            party.setOrganisation(scenario.originalType == PartyKind.COMPANY);
            partyRepository.saveAndFlush(party);
            if (scenario == ReplacementCase.PAYING_GUARDIAN) {
                debtorDetailRepository.saveAndFlush(DebtorDetailEntity.builder().partyId(920010L).build());
                DefendantAccountPartiesEntity guardian = defendantAccountPartiesRepository.findById(920011L)
                    .orElseThrow();
                guardian.setDebtor(true);
                defendantAccountPartiesRepository.saveAndFlush(guardian);
            }
        }

        private ResultActions replaceParty(ReplacementCase scenario, int version) throws Exception {
            return replaceParty(scenario.guardian(), scenario.replacementType == PartyKind.COMPANY, version,
                scenario.guardian() ? "920011" : "20010", scenario == ReplacementCase.PAYING_GUARDIAN);
        }

        private ResultActions replaceParty(boolean guardian, boolean organisation, int version) throws Exception {
            return replaceParty(guardian, organisation, version, guardian ? "920011" : "20010");
        }

        private ResultActions replaceParty(boolean guardian, boolean organisation, int version, String dapId)
            throws Exception {
            return replaceParty(guardian, organisation, version, dapId, false);
        }

        private ResultActions replaceParty(boolean guardian, boolean organisation, int version, String dapId,
            boolean debtor) throws Exception {
            String details = organisation
                ? "\"organisation_details\": {\"organisation_name\": \"Converted Co Ltd\"}"
                : "\"individual_details\": {\"surname\": \"Updated Surname\"}";
            String body = """
                {
                  "defendant_account_party_type": "%s",
                  "is_debtor": %s,
                  "party_details": {"party_id": "%s", "organisation_flag": %s, %s}
                }
                """.formatted(guardian ? "Parent/Guardian" : "Defendant", debtor, guardian ? "920010" : "20010",
                    organisation, details);
            return mockMvc.perform(put("/defendant-accounts/20010/defendant-account-parties/" + dapId)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(authorisedHeaders(userStateStub.getBearerToken(), "78", "\"" + version + "\""))
                .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));
        }
    }

    private enum PartyKind {
        INDIVIDUAL, COMPANY
    }

    private enum QueueFailure {
        REJECTED, EXCEPTION
    }

    private enum ReplacementCase {
        INDIVIDUAL_DEFENDANT("Individual defendant", AssociationType.DEFENDANT,
            PartyKind.INDIVIDUAL, PartyKind.INDIVIDUAL, "Update Defendant", PersonalDataProcessingCategory.ALTERATION),
        COMPANY_DEFENDANT("Company defendant", AssociationType.DEFENDANT,
            PartyKind.COMPANY, PartyKind.COMPANY, "Update Defendant", PersonalDataProcessingCategory.ALTERATION),
        NON_PAYING_GUARDIAN("Non-paying guardian", AssociationType.PARENT_GUARDIAN,
            PartyKind.INDIVIDUAL, PartyKind.INDIVIDUAL, "Update Parent/Guardian",
            PersonalDataProcessingCategory.ALTERATION),
        PAYING_GUARDIAN("Paying guardian", AssociationType.PARENT_GUARDIAN,
            PartyKind.INDIVIDUAL, PartyKind.INDIVIDUAL, "Update Parent/Guardian",
            PersonalDataProcessingCategory.ALTERATION),
        COMPANY_TO_INDIVIDUAL("Company to individual", AssociationType.DEFENDANT,
            PartyKind.COMPANY, PartyKind.INDIVIDUAL, "Convert Company to Individual",
            PersonalDataProcessingCategory.COLLECTION),
        INDIVIDUAL_TO_COMPANY("Individual to company", AssociationType.DEFENDANT,
            PartyKind.INDIVIDUAL, PartyKind.COMPANY, "Convert Individual to Company",
            PersonalDataProcessingCategory.ERASURE);

        private final String description;
        private final AssociationType associationType;
        private final PartyKind originalType;
        private final PartyKind replacementType;
        private final String businessIdentifier;
        private final PersonalDataProcessingCategory category;

        ReplacementCase(String description, AssociationType associationType, PartyKind originalType,
            PartyKind replacementType, String businessIdentifier, PersonalDataProcessingCategory category) {

            this.description = description;
            this.associationType = associationType;
            this.originalType = originalType;
            this.replacementType = replacementType;
            this.businessIdentifier = businessIdentifier;
            this.category = category;
        }

        boolean guardian() {
            return associationType == AssociationType.PARENT_GUARDIAN;
        }

        int logCount() {
            return this == INDIVIDUAL_TO_COMPANY ? 2 : 1;
        }

        @Override
        public String toString() {
            return description;
        }
    }

    private record ReplacementFailure(ReplacementCase replacement, boolean removalLog, QueueFailure queueFailure) {
        @Override
        public String toString() {
            return replacement + (removalLog ? " guardian removal log " : " replacement log ") + queueFailure;
        }
    }

    private record AssociationState(Long associationId, Long accountId, Long partyId,
        AssociationType associationType, Boolean debtor) {
    }

    @Test
    @Sql(
        scripts = "classpath:db/insertData/update_into_parties.sql",
        executionPhase = BEFORE_TEST_METHOD
    )
    @DisplayName("OPAL: PUT Replace DAP - account controls return 422 for P/G replacement")
    @JiraStory("PO-5757")
    @JiraEpic("PO-2990")
    @JiraTestKey("PO-9387")
    void put_replaceParentGuardian_returns422_whenBlockedByAccountControls() throws Exception {
        long defendantAccountId = 20010L;
        Integer currentVersion = versionFor(defendantAccountId);

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, "\"" + currentVersion + "\"");

        String body = """
            {
                "defendant_account_party_type": "Parent/Guardian",
                "is_debtor": true,
                "party_details": {
                    "party_id": "920010",
                    "organisation_flag": false,
                    "individual_details": {
                        "title": "Mr",
                        "forenames": "Blocked",
                        "surname": "Guardian"
                    }
                }
            }
            """;

        ResultActions res = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/920011")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(withRequiredPartyFields(body))
        );

        log.info("PUT DAP account controls resp:\n{}", res.andReturn().getResponse().getContentAsString());

        res.andExpect(status().isUnprocessableEntity())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.title").value("Unprocessable Content"))
            .andExpect(jsonPath("$.status").value(422))
            .andExpect(jsonPath("$.detail").value(
                "Defendant account update blocked: Account Status Check failed because account_status is CS."))
            .andExpect(jsonPath("$.retriable").value(false));

        assertEquals(currentVersion, versionFor(defendantAccountId));
        verify(loggingService, never()).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("OPAL: PUT Replace DAP – Not Found (account not in BU)")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6063")
    void put_notFound_whenAccountNotInHeaderBU() throws Exception {
        userStateStub.addPermissions((short) 99, FinesPermission.values());
        Integer currentVersion = versionFor(20010L);

        HttpHeaders headers = new HttpHeaders();
        headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "99");
        headers.add(HttpHeaders.IF_MATCH, "\"" + currentVersion + "\"");

        String body = """
            {
                "defendant_account_party_type": "Defendant",
                "is_debtor": true,
                "party_details": {
                "party_id": "20010",
                "organisation_flag": true,
                "organisation_details": { "organisation_name": "PutCo Ltd" }
                }
            }
            """;

        ResultActions res = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/20010")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(withRequiredPartyFields(body))
        );

        log.info("PUT DAP wrong BU resp:\n{}", res.andReturn().getResponse().getContentAsString());

        res.andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"));
        verify(loggingService, never()).personalDataAccessLogAsync(any());
    }

    @Test
    @DisplayName("OPAL: PUT Replace DAP – Happy path (updates party + debtor + bumps version)")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6067")
    void put_happyPath_updates_andReturnsResponse() throws Exception {

        Integer currentVersion = versionFor(20010L);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, etag);

        String body = """
            {
                "defendant_account_party_type": "Defendant",
                "is_debtor": true,
                "party_details": {
                 "party_id": "20010",
                 "organisation_flag": true,
                  "organisation_details": { "organisation_name": "PutCo Ltd" }
                },
                "address": {
                "address_line_1": "100 Put Street",
                "postcode": "PU1 1TT"
                },
                    "contact_details": {
                    "primary_email_address": "putco@example.com",
                    "work_telephone_number": "0207000000"
                },
                    "vehicle_details": {
                    "vehicle_make_and_model": "VW Golf",
                    "vehicle_registration": "PU70ABC"
                },
                    "employer_details": {
                    "employer_name": "Put Employer",
                    "employer_address": {
                        "address_line_1": "1 Employer Way",
                        "postcode": "EM1 1AA"
                    }
                },
                    "language_preferences": {
                    "document_language_preference": { "language_code": "EN" },
                    "hearing_language_preference":  { "language_code": "CY" }
                 }
            }
            """;

        ResultActions call = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/20010")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(withRequiredPartyFields(body))
        );

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("PUT DAP happy path resp:\n{}", resp);

        String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

        call.andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));
    }

    @Test
    @DisplayName("OPAL: PUT Replace DAP – DAP not found on account")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6062")
    void put_notFound_whenDapMissing() throws Exception {
        Integer currentVersion = versionFor(20010L);

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, "\"" + currentVersion + "\"");

        String body = """
            {
                    "defendant_account_party_type": "Defendant",
                    "party_details": {
                    "party_id": "20010",
                    "organisation_flag": true,
                    "organisation_details": { "organisation_name": "StillCo" }
                 }
            }
            """;

        ResultActions res = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/99999")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(withRequiredPartyFields(body))
        );

        log.info("PUT DAP missing DAP resp:\n{}", res.andReturn().getResponse().getContentAsString());

        res.andExpect(status().isNotFound())
            .andExpect(content().contentType(MediaType.APPLICATION_PROBLEM_JSON))
            .andExpect(jsonPath("$.type").value("https://hmcts.gov.uk/problems/entity-not-found"));
    }

    @Test
    @DisplayName("OPAL: PUT Replace DAP – Individual aliases upsert/trim on isolated IDs (22004)")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6066")
    void put_individual_aliases_upsert_and_trim() throws Exception {
        Integer currentVersion = versionFor(22004L);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, etag);

        String body = """
            {
              "defendant_account_party_type": "Defendant",
              "is_debtor": false,
              "party_details": {
                "party_id": "22004",
                "organisation_flag": false,
                "individual_details": {
                  "forenames": "MainForenames",
                  "surname": "MainSurname",
                  "individual_aliases": [
                    { "alias_id": "2200401", "sequence_number": 1, "forenames": "Jane", "surname": "Doe" },
                    { "alias_id": "","sequence_number": 2, "forenames": "J.", "surname": "Smith" }
                  ]
                }
              }
            }
            """;

        ResultActions call = mockMvc.perform(
            put("/defendant-accounts/22004/defendant-account-parties/22004")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("PUT DAP individual aliases (22004) resp:\n{}", resp);

        String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

        call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

        List<AliasEntity> aliases = aliasesForParty(22004L);

        assertEquals(2, aliases.size());
        assertEquals(1, aliases.get(0).getSequenceNumber());
        assertEquals(2200401L, aliases.get(0).getAliasId());
        assertEquals("Jane", aliases.get(0).getForenames());
        assertEquals("Doe", aliases.get(0).getSurname());
        assertNull(aliases.get(0).getOrganisationName());

        assertEquals(2, aliases.get(1).getSequenceNumber());
        assertNotNull(aliases.get(1).getAliasId());
        assertNotEquals(2200401L, aliases.get(1).getAliasId());
        assertEquals("J.", aliases.get(1).getForenames());
        assertEquals("Smith", aliases.get(1).getSurname());
        assertNull(aliases.get(1).getOrganisationName());

        Integer updatedVersion = versionFor(22004L);
        assertEquals(currentVersion + 1, updatedVersion);
    }

    @Test
    @Sql(scripts = "classpath:db/insertData/update_into_parties.sql", executionPhase = BEFORE_TEST_METHOD)
    @DisplayName("OPAL: PUT Replace DAP – Organisation aliases upsert (update + insert) and trim (delete missing)")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6068")
    void put_org_aliases_upsert_and_trim() throws Exception {
        Integer currentVersion = versionFor(20010L);
        assertNotNull(currentVersion);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, etag);

        String body = """
            {
              "defendant_account_party_type": "Defendant",
              "is_debtor": true,
              "party_details": {
                "party_id": "20010",
                "organisation_flag": true,
                "organisation_details": {
                  "organisation_name": "PutCo Ltd",
                  "organisation_aliases": [
                    { "alias_id": 200101, "sequence_number": 2, "organisation_name": "PutCo Alias One (updated)" },
                    { "sequence_number": 3, "organisation_name": "PutCo Alias Three (new)" }
                  ]
                }
              },
              "address": { "address_line_1": "100 Put Street", "postcode": "PU1 1TT" },
              "contact_details": { "primary_email_address": "putco@example.com",
              "work_telephone_number": "0207000000" },
              "vehicle_details": { "vehicle_make_and_model": "VW Golf", "vehicle_registration": "PU70ABC" },
              "employer_details": {
                "employer_name": "Put Employer",
                "employer_address": { "address_line_1": "1 Employer Way", "postcode": "EM1 1AA" }
              },
              "language_preferences": {
                "document_language_preference": { "language_code": "EN" },
                "hearing_language_preference":  { "language_code": "CY" }
              }
            }
            """;

        ResultActions call = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/20010")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("PUT DAP (org aliases upsert/trim) resp:\n{}", resp);

        String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";
        call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

        List<AliasEntity> aliases = aliasesForParty(20010L);

        assertEquals(2, aliases.size(), "Expected exactly 2 aliases after upsert+trim");

        AliasEntity firstAlias = aliases.get(0);
        assertEquals(2, firstAlias.getSequenceNumber());
        assertEquals(200101L, firstAlias.getAliasId());
        assertEquals("PutCo Alias One (updated)", firstAlias.getOrganisationName());
        assertNull(firstAlias.getSurname());
        assertNull(firstAlias.getForenames());

        AliasEntity secondAlias = aliases.get(1);
        assertEquals(3, secondAlias.getSequenceNumber());
        Long newId = secondAlias.getAliasId();
        assertNotNull(newId);
        assertNotEquals(200102L, newId, "Omitted alias 200102 must have been deleted");
        assertEquals("PutCo Alias Three (new)", secondAlias.getOrganisationName());
        assertNull(secondAlias.getSurname());
        assertNull(secondAlias.getForenames());

        assertEquals(0, aliasCountFor(20010L, 200102L), "Alias 200102 should be trimmed");

        Integer updatedVersion = versionFor(20010L);
        assertEquals(currentVersion + 1, updatedVersion);
    }

    @Test
    @Sql(scripts = "classpath:db/insertData/update_into_parties.sql", executionPhase = BEFORE_TEST_METHOD)
    @DisplayName("OPAL: PUT Replace DAP – is_debtor = false -> clear debtor fields but do not delete row")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6065")
    void put_replace_dap_isDebtorFalse_clearsDebtorFieldsButKeepsRow() throws Exception {
        Integer currentVersion = versionFor(20010L);
        assertNotNull(currentVersion);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, etag);

        String body = """
                {
                "defendant_account_party_type": "Defendant",
                "is_debtor": false,
                "party_details": {
                "party_id": "20010",
                    "organisation_flag": true,
                    "organisation_details": {
                    "organisation_name": "PutCo Ltd",
                        "organisation_aliases": [
                    { "alias_id": 200101, "sequence_number": 2, "organisation_name": "PutCo Alias One (updated)" },
                    { "sequence_number": 3, "organisation_name": "PutCo Alias Three (new)" }
                      ]
                }
            },
                "address": { "address_line_1": "100 Put Street", "postcode": "PU1 1TT" },
                "contact_details": {},
                "vehicle_details": {},
                "employer_details": {},
                "language_preferences": {}
            }
            """;

        ResultActions call = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/20010")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(withRequiredPartyFields(body)));

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("PUT DAP (is_debtor=false) resp:\n{}", ToJsonString.toPrettyJson(resp));

        String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";
        call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

        var debtorDetail = debtorDetailFor(20010L);

        assertEquals(20010L, debtorDetail.getPartyId());
        assertNull(debtorDetail.getVehicleMake(), "vehicle_make should be cleared to null");
        assertNull(debtorDetail.getVehicleRegistration(), "vehicle_registration should be cleared to null");
        assertNull(debtorDetail.getEmployerName(), "employer_name should be cleared to null");
        assertNull(debtorDetail.getDocumentLanguage(), "document_language should be cleared to null");

        Integer updatedVersion = versionFor(20010L);
        assertEquals(currentVersion + 1, updatedVersion);
    }

    @Test
    @Sql(scripts = "classpath:db/insertData/update_into_parties.sql", executionPhase = BEFORE_TEST_METHOD)
    @DisplayName("OPAL: PUT Replace DAP – is_debtor = true -> upsert debtor details (create/update)")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6061")
    void put_replace_dap_isDebtorTrue_upsertsDebtorDetails() throws Exception {
        Integer currentVersion = versionFor(20010L);
        assertNotNull(currentVersion);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, etag);

        String body = """
                {
                "defendant_account_party_type": "Defendant",
                "is_debtor": true,
                "party_details": {
                "party_id": "20010",
                    "organisation_flag": true,
                    "organisation_details": {
                    "organisation_name": "PutCo Ltd",
                        "organisation_aliases": [
                    { "alias_id": 200101, "sequence_number": 2, "organisation_name": "PutCo Alias One (updated)" },
                    { "sequence_number": 3, "organisation_name": "PutCo Alias Three (new)" }
                      ]
                }
            },
                "address": { "address_line_1": "100 Put Street", "postcode": "PU1 1TT" },
                "contact_details": { "primary_email_address": "putco@example.com",
                "work_telephone_number": "0207000000" },
                "vehicle_details": { "vehicle_make_and_model": "VW Golf", "vehicle_registration": "PU70ABC" },
                "employer_details": {
                "employer_name": "Put Employer",
                    "employer_address": { "address_line_1": "1 Employer Way", "postcode": "EM1 1AA" }
            },
                "language_preferences": {
                "document_language_preference": { "language_code": "EN" },
                "hearing_language_preference":  { "language_code": "CY" }
            }
            }
            """;

        ResultActions call = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/20010")
                .headers(headers)
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

        String resp = call.andReturn().getResponse().getContentAsString();
        log.info("PUT DAP (is_debtor=true) resp:\n{}", resp);

        String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";
        call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
            .andExpect(content().contentType(MediaType.APPLICATION_JSON))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

        var debtorDetail = debtorDetailFor(20010L);

        assertEquals(20010L, debtorDetail.getPartyId());
        assertEquals("VW Golf", debtorDetail.getVehicleMake());
        assertEquals("PU70ABC", debtorDetail.getVehicleRegistration());
        assertEquals("Put Employer", debtorDetail.getEmployerName());
        assertEquals("1 Employer Way", debtorDetail.getEmployerAddressLine1());
        assertEquals(Language.ENGLISH, debtorDetail.getDocumentLanguage());

        Integer updatedVersion = versionFor(20010L);
        assertEquals(currentVersion + 1, updatedVersion);
    }

    @Test
    @Sql(scripts = "classpath:db/insertData/update_into_parties.sql", executionPhase = BEFORE_TEST_METHOD)
    @DisplayName("OPAL: PUT Replace DAP – individual to organisation removes parent/guardian DAP in same tx")
    @JiraStory("PO-1963")
    @JiraEpic("PO-1970")
    @JiraTestKey("PO-6064")
    void put_convertIndividualToOrganisation_removesParentGuardianParty() throws Exception {
        int parentGuardianCountBefore = partyAssociationCountFor(20010L, AssociationType.PARENT_GUARDIAN);
        assertEquals(1, parentGuardianCountBefore);

        Integer currentVersion = versionFor(20010L);
        String etag = "\"" + currentVersion + "\"";

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userStateStub.getBearerToken());
        headers.add("Business-Unit-Id", "78");
        headers.add(HttpHeaders.IF_MATCH, etag);

        String body = """
            {
                "defendant_account_party_type": "Defendant",
                "is_debtor": false,
                "party_details": {
                    "party_id": "20010",
                    "organisation_flag": true,
                    "organisation_details": {
                        "organisation_name": "Converted Co Ltd"
                    }
                }
            }
            """;

        ResultActions call = mockMvc.perform(
            put("/defendant-accounts/20010/defendant-account-parties/20010")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .headers(headers)
                .contentType(MediaType.APPLICATION_JSON)
                .content(withRequiredPartyFields(body)));

        call.andExpect(status().isOk())
            .andExpect(header().string(HttpHeaders.ETAG, "\"" + (currentVersion + 1) + "\""))
            .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

        int parentGuardianCountAfter = partyAssociationCountFor(20010L, AssociationType.PARENT_GUARDIAN);
        assertEquals(0, parentGuardianCountAfter);
    }


    @Nested
    @Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts_put_methods.sql", executionPhase = BEFORE_TEST_METHOD)
    @Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts_put_methods.sql", executionPhase = AFTER_TEST_METHOD)
    //Suppressed LineLength as required for JSON comparison
    @SuppressWarnings("LineLength")
    class ReplaceDefendantAccountPartyTests {

        private static final String EXPECTED_AMENDED_BY = "L078JG";
        private static final String EXPECTED_AMENDED_BY_NAME = "opal-test@HMCTS.NET";

        @Test
        @DisplayName("OPAL: PUT Replace DAP – Single name change creates one amendment.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8770")
        void put_singleNameChangeCreatesOneAmendment() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.setBearerAuth(userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "Changed Forenames",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "1990-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22005",
                    "postcode": "SE2 0AA"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(1, amendments.size());
            assertAmendment(amendments.getFirst(), "Mr SeedForenames22005 SeedSurname22005",
                "Mr Changed Forenames SeedSurname22005");
            assertAuditIdentity(amendments);

            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @DisplayName("OPAL: PUT Replace DAP – Company name change creates one amendment.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8773")
        void put_companyNameChangeCreatesOneAmendment() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22006L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22006",
                    "organisation_flag": true,
                    "organisation_details": {
                        "organisation_name": "Changed Org"
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22006",
                    "postcode": "SE2 0AA"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22006/defendant-account-parties/22006").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22006L);

            assertEquals(1, amendments.size());
            assertAmendment(amendments.getFirst(), "Seed Org", "Changed Org");

            assertNotNull(lastChangedDateFor(22006L));

            Integer updatedVersion = versionFor(22006L);
            assertEquals(currentVersion + 1, updatedVersion);
        }


        @Test
        @Tag("ExtendedTest")
        @DisplayName("OPAL: PUT Replace DAP – Company name and address changes creates multiple amendments.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8774")
        void put_companyNameAddressChangeCreatesManyAmendments() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22006L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22006",
                    "organisation_flag": true,
                    "organisation_details": {
                        "organisation_name": "Changed Org"
                    }
                  },
                  "address": {
                    "address_line_1": "Changed Address 22006",
                    "postcode": "SE3 0BB"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22006/defendant-account-parties/22006").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22006L);

            assertEquals(3, amendments.size());
            assertAmendment(amendments.get(0), "Seed Org", "Changed Org");
            assertAmendment(amendments.get(1), "Seed Address 22006", "Changed Address 22006");
            assertAmendment(amendments.get(2), "SE2 0AA", "SE3 0BB");
            assertAuditIdentity(amendments);


            assertNotNull(lastChangedDateFor(22006L));

            Integer updatedVersion = versionFor(22006L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        private void assertAuditIdentity(List<AmendmentEntity> amendments) {
            for (AmendmentEntity amendment : amendments) {
                assertEquals(EXPECTED_AMENDED_BY, amendment.getAmendedBy());
                assertEquals(EXPECTED_AMENDED_BY_NAME, amendment.getAmendedByName());
            }
        }

        private void assertAmendment(AmendmentEntity amendment, String expectedOldValue, String expectedNewValue) {
            assertEquals(expectedOldValue, amendment.getOldValue());
            assertEquals(expectedNewValue, amendment.getNewValue());
        }

        @Test
        @DisplayName("OPAL: PUT Replace DAP – Multiple alias changes creates multiple amendments.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8775")
        void put_manyAliasChangesCreatesManyAmendments() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "SeedForenames22005",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "1990-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "Changed Forename", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "Changed Forename", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22005",
                    "postcode": "SE2 0AA"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(2, amendments.size());
            assertAmendment(amendments.get(0), "AliasForenamesSeed AliasSurnameSeed",
                "Changed Forename AliasSurnameSeed");
            assertAmendment(amendments.get(1), "AliasForenamesSeed AliasSurnameSeed",
                "Changed Forename AliasSurnameSeed");

            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @DisplayName("OPAL: PUT Replace DAP – multiple address changes creates multiple amendments.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8772")
        void put_manyAddressChangesCreatesManyAmendments() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "SeedForenames22005",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "1990-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Changed Address 22005",
                    "postcode": "SE3 0BB"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(2, amendments.size());
            assertAmendment(amendments.get(0), "Seed Address 22005", "Changed Address 22005");
            assertAmendment(amendments.get(1), "SE2 0AA", "SE3 0BB");


            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @DisplayName("OPAL: PUT Replace DAP – Postcode changes creates single amendment.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8776")
        void put_postcodeChangeCreatesSingleAmendment() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "SeedForenames22005",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "1990-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22005",
                    "postcode": "NEW PC0"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(1, amendments.size());
            assertAmendment(amendments.getFirst(), "SE2 0AA", "NEW PC0");

            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @DisplayName("OPAL: PUT Replace DAP – Date of birth change creates single amendment.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8767")
        void put_dobChangeCreatesSingleAmendment() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "SeedForenames22005",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "2000-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22005",
                    "postcode": "SE2 0AA"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(1, amendments.size());
            assertAmendment(amendments.getFirst(), "1990-01-01 00:00:00", "2000-01-01 00:00:00");

            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @Tag("ExtendedTest")
        @DisplayName("OPAL: PUT Replace DAP – Name and date of birth change creates two amendments.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8771")
        void put_nameAndDOBChangeCreatesTwoAmendments() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "Changed Name",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "2000-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22005",
                    "postcode": "SE2 0AA"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(2, amendments.size());
            assertAmendment(amendments.get(0), "Mr SeedForenames22005 SeedSurname22005",
                "Mr Changed Name SeedSurname22005");
            assertAmendment(amendments.get(1), "1990-01-01 00:00:00", "2000-01-01 00:00:00");

            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @Tag("ExtendedTest")
        @DisplayName("OPAL: PUT Replace DAP – Name plus alias changes creates multiple amendments.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8769")
        void put_nameAndAliasChangeCreatesManyAmendments() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "Changed Forename",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "1990-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "Changed ForenamesAlias", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "Changed SurnameAlias" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22005",
                    "postcode": "SE2 0AA"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(3, amendments.size());
            assertAmendment(amendments.get(0), "Mr SeedForenames22005 SeedSurname22005",
                "Mr Changed Forename SeedSurname22005");
            assertAmendment(amendments.get(1), "AliasForenamesSeed AliasSurnameSeed",
                "Changed ForenamesAlias AliasSurnameSeed");
            assertAmendment(amendments.get(2), "AliasForenamesSeed AliasSurnameSeed",
                "AliasForenamesSeed Changed SurnameAlias");

            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @Tag("ExtendedTest")
        @DisplayName("OPAL: PUT Replace DAP – Name and address changes creates multiple amendments.")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8768")
        void put_nameAddressChangeCreatesManyAmendments() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "Changed Forenames",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "1990-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Changed Address 22005",
                    "postcode": "NEW PC0"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));

            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(3, amendments.size());
            assertAmendment(amendments.get(0), "Mr SeedForenames22005 SeedSurname22005",
                "Mr Changed Forenames SeedSurname22005");
            assertAmendment(amendments.get(1), "Seed Address 22005", "Changed Address 22005");
            assertAmendment(amendments.get(2), "SE2 0AA", "NEW PC0");

            assertNotNull(lastChangedDateFor(22005L));

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }

        @Test
        @DisplayName("OPAL: PUT Replace DAP – No field changes creates no amendments")
        @JiraStory("PO-2471")
        @JiraEpic("PO-1970")
        @JiraTestKey("PO-8766")
        void put_noChangeCreatesNoAmendment() throws Exception {
            userStateStub.addPermissions((short) 78, FinesPermission.values());

            Integer currentVersion = versionFor(22005L);
            String etag = "\"" + currentVersion + "\"";

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.AUTHORIZATION, userStateStub.getBearerToken());
            headers.add("Business-Unit-Id", "78");
            headers.add(HttpHeaders.IF_MATCH, etag);

            String body = """
                {
                  "defendant_account_party_type": "Defendant",
                  "is_debtor": false,
                  "party_details": {
                    "party_id": "22005",
                    "organisation_flag": false,
                    "individual_details": {
                      "title": "Mr",
                      "forenames": "SeedForenames22005",
                      "surname": "SeedSurname22005",
                      "date_of_birth": "1990-01-01",
                      "national_insurance_number": "SNI22005",
                      "individual_aliases": [
                        { "alias_id": "2200501", "sequence_number": 1, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" },
                        { "alias_id": "2200502", "sequence_number": 2, "forenames": "AliasForenamesSeed", "surname": "AliasSurnameSeed" }
                      ]
                    }
                  },
                  "address": {
                    "address_line_1": "Seed Address 22005",
                    "postcode": "SE2 0AA"
                  }
                }
                """;

            ResultActions call = mockMvc.perform(
                put("/defendant-accounts/22005/defendant-account-parties/22005").headers(headers)
                    .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                    .contentType(MediaType.APPLICATION_JSON).content(withRequiredPartyFields(body)));
            String expectedNextEtag = "\"" + (currentVersion + 1) + "\"";

            call.andExpect(status().isOk()).andExpect(header().string(HttpHeaders.ETAG, expectedNextEtag))
                .andExpect(content().contentType(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.defendant_account_party.defendant_account_party_type").value("Defendant"));

            List<AmendmentEntity> amendments = defendantAccountAmendmentsFor(22005L);

            assertEquals(0, amendments.size());

            Integer updatedVersion = versionFor(22005L);
            assertEquals(currentVersion + 1, updatedVersion);
        }
    }

    private String withRequiredPartyFields(String body) throws Exception {
        ObjectNode party = (ObjectNode) objectMapper.readTree(body);
        if (!party.has("is_debtor")) {
            party.put("is_debtor", false);
        }

        ObjectNode address = party.has("address") && party.get("address").isObject()
            ? (ObjectNode) party.get("address") : party.putObject("address");
        addRequiredNulls(address, "address_line_2", "address_line_3", "address_line_4", "address_line_5",
            "postcode");
        if (!address.has("address_line_1")) {
            address.put("address_line_1", "");
        }

        addRequiredNulls(party, "contact_details", "vehicle_details", "employer_details", "language_preferences");
        if (party.get("employer_details").isObject() && party.get("employer_details").isEmpty()) {
            party.putNull("employer_details");
        }
        completePartyDetails((ObjectNode) party.get("party_details"));
        completeContactDetails(party.get("contact_details"));
        completeVehicleDetails(party.get("vehicle_details"));
        completeEmployerDetails(party.get("employer_details"));
        completeLanguagePreferences(party.get("language_preferences"));
        return objectMapper.writeValueAsString(party);
    }

    private void completePartyDetails(ObjectNode partyDetails) {
        JsonNode organisationDetails = partyDetails.get("organisation_details");
        if (organisationDetails != null && organisationDetails.isObject()) {
            JsonNode aliases = organisationDetails.get("organisation_aliases");
            if (aliases != null && aliases.isArray()) {
                aliases.forEach(alias -> addRequiredText((ObjectNode) alias, "alias_id", ""));
            }
        }
        JsonNode individualDetails = partyDetails.get("individual_details");
        if (individualDetails != null && individualDetails.isObject()) {
            ObjectNode individual = (ObjectNode) individualDetails;
            addRequiredNulls(individual, "title", "forenames", "date_of_birth", "age",
                "national_insurance_number", "individual_aliases");
            JsonNode aliases = individual.get("individual_aliases");
            if (aliases != null && aliases.isArray()) {
                aliases.forEach(alias -> addRequiredNulls((ObjectNode) alias, "forenames"));
            }
        }
    }

    private void completeContactDetails(JsonNode contactDetails) {
        if (contactDetails != null && contactDetails.isObject()) {
            addRequiredNulls((ObjectNode) contactDetails, "primary_email_address", "secondary_email_address",
                "mobile_telephone_number", "home_telephone_number", "work_telephone_number");
        }
    }

    private void completeVehicleDetails(JsonNode vehicleDetails) {
        if (vehicleDetails != null && vehicleDetails.isObject()) {
            addRequiredNulls((ObjectNode) vehicleDetails, "vehicle_make_and_model", "vehicle_registration");
        }
    }

    private void completeEmployerDetails(JsonNode employerDetails) {
        if (employerDetails != null && employerDetails.isObject()) {
            ObjectNode employer = (ObjectNode) employerDetails;
            addRequiredNulls(employer, "employer_name", "employer_reference", "employer_email_address",
                "employer_telephone_number", "employer_address");
            JsonNode employerAddress = employer.get("employer_address");
            if (employerAddress != null && employerAddress.isObject()) {
                ObjectNode address = (ObjectNode) employerAddress;
                addRequiredNulls(address, "address_line_2", "address_line_3", "address_line_4", "address_line_5",
                    "postcode");
            }
        }
    }

    private void completeLanguagePreferences(JsonNode languagePreferences) {
        if (languagePreferences != null && languagePreferences.isObject()) {
            ObjectNode preferences = (ObjectNode) languagePreferences;
            addRequiredNulls(preferences, "document_language_preference", "hearing_language_preference");
            completeLanguagePreference(preferences.get("document_language_preference"));
            completeLanguagePreference(preferences.get("hearing_language_preference"));
        }
    }

    private void completeLanguagePreference(JsonNode languagePreference) {
        if (languagePreference != null && languagePreference.isObject()) {
            ObjectNode preference = (ObjectNode) languagePreference;
            if (!preference.has("language_display_name")) {
                preference.put("language_display_name", "CY".equals(preference.path("language_code").asText())
                    ? "Welsh and English" : "English only");
            }
        }
    }

    private void addRequiredNulls(ObjectNode object, String... fields) {
        for (String field : fields) {
            if (!object.has(field)) {
                object.putNull(field);
            }
        }
    }

    private void addRequiredText(ObjectNode object, String field, String value) {
        if (!object.has(field)) {
            object.put(field, value);
        }
    }
}
