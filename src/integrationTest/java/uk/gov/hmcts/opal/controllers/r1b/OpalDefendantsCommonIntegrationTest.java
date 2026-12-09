package uk.gov.hmcts.opal.controllers.r1b;

import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_CLASS;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_CLASS;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.context.ActiveProfiles;
import uk.gov.hmcts.opal.release.Release1BEnabled;
import uk.gov.hmcts.opal.repository.LocalJusticeAreaLegacyRepository;
import org.springframework.test.context.jdbc.Sql;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration"})
@Sql(scripts = "classpath:db/insertData/insert_into_defendant_accounts.sql", executionPhase = BEFORE_TEST_CLASS)
@Sql(scripts = "classpath:db/deleteData/delete_from_defendant_accounts.sql", executionPhase = AFTER_TEST_CLASS)
@Slf4j(topic = "opal.OpalDefendantsCommonIntegrationTest")
class OpalDefendantsCommonIntegrationTest extends AbstractCommonDefendantsIntegrationTest implements Release1BEnabled {

    @Autowired
    private LocalJusticeAreaLegacyRepository localJusticeAreaLegacyRepository;

    @Test
    @Transactional
    @JiraStory("PO-10738")
    @JiraEpic("PO-9031")
    void enforcementStatus_readsLjaFromOpalTable() throws Exception {
        var legacyArea = localJusticeAreaLegacyRepository.findById((short) 240).orElseThrow();
        legacyArea.setName("Legacy-only LJA");
        localJusticeAreaLegacyRepository.saveAndFlush(legacyArea);

        mockMvc.perform(get(URL_BASE + "/78/enforcement-status")
                .with(userStateStub.getAuthenticaitonRequestPostProcessor())
                .header("authorization", userStateStub.getBearerToken()))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.enforcement_override.lja.lja_name").value("Tyne & Wear LJA"));
    }

    @Test
    @JiraStory("PO-2287")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6005")
    void testGetHeaderSummaryInd() throws Exception {
        super.getHeaderSummary_Individual(log);
    }

    @Test
    @JiraStory("PO-2287")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6006")
    void testGetHeaderSummaryOrg() throws Exception {
        super.getHeaderSummary_Organisation(log);
    }

    @Test
    @JiraStory("PO-2297")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6004")
    void testGetHeaderSummary_PO2297_Individual_UsesDefendantAccountPartyId() throws Exception {
        super.testGetHeaderSummary_Individual_UsesDefendantAccountPartyId(log);
    }

    @Test
    @JiraStory("PO-2297")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6015")
    void testGetHeaderSummary_PO2297_Organisation_UsesDefendantAccountPartyId() throws Exception {
        super.testGetHeaderSummary_Organisation_UsesDefendantAccountPartyId(log);
    }


    @Test
    @JiraStory("PO-2287")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6013")
    void get_header_summary_throws_not_found() throws Exception {
        super.testGetHeaderSummary_ThrowsNotFound(log);
    }

    @Test
    @JiraStory("PO-1716")
    @JiraEpic("PO-977")
    @JiraTestKey("PO-6011")
    void testGetPaymentTermsLatest_Success() throws Exception {
        super.testGetPaymentTerms(log);
    }

    @Test
    @JiraStory("PO-1716")
    @JiraEpic("PO-977")
    @JiraTestKey("PO-6009")
    void testGetPaymentTermsLatest_NoPaymentTermFoundForId() throws Exception {
        super.testGetPaymentTermsLatest_NoPaymentTermFoundForId(log);
    }

    @Test
    @JiraStory("PO-2119")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6000")
    void opal_exceptionContainsRetriableField() throws Exception {
        super.testEntityNotFoundExceptionContainsRetriable(log);
    }

    @Tag("ExtendedTest")
    @Test
    @JiraStory("PO-2119")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6014")
    void opal_wrongMediaTypeContainsRetriableField() throws Exception {
        super.testWrongMediaTypeContainsRetriableField(log);
    }

    @Test
    @JiraStory("PO-2119")
    @JiraEpic("PO-812")
    @JiraTestKey("PO-6003")
    void testInvalidBodyContainsRetriable() throws Exception {
        super.testInvalidBodyContainsRetriable(log);
    }

    @Test
    @JiraStory("PO-1696")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-6010")
    void testGetEnforcementStatus() throws Exception {
        super.testGetEnforcementStatus(log, false);
    }

    @Tag("ExtendedTest")
    @Test
    @JiraStory("PO-9718")
    @JiraEpic("PO-2821")
    void testGetEnforcementStatus_child() throws Exception {
        super.testGetEnforcementStatus_child(log, false);
    }

    @Tag("ExtendedTest")
    @Test
    @JiraStory("PO-9718")
    @JiraEpic("PO-2821")
    void testGetEnforcementStatus_defendantAccountPartyDoBIsNull() throws Exception {
        super.testGetEnforcementStatus_defendantAccountPartyDoBIsNull(log);
    }

    @Test
    @JiraStory("PO-1696")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-6016")
    void testGetEnforcementStatus_forbidden_returns403() throws Exception {
        super.testGetEnforcementStatus_forbidden();
    }

    @Test
    @JiraStory("PO-1696")
    @JiraEpic("PO-1675")
    @JiraTestKey("PO-6007")
    void testGetEnforcementStatus_notFound_returns404() throws Exception {
        super.testGetEnforcementStatus_notFound();
    }
}
