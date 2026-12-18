package uk.gov.hmcts.opal.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceUnitUtil;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration"})
@DisplayName("Creditor Account Repository Integration Tests")
@Sql(
    scripts = "classpath:db/insertData/insert_into_creditor_accounts_entity_graph.sql",
    executionPhase = BEFORE_TEST_METHOD
)
@Sql(
    scripts = "classpath:db/deleteData/delete_from_creditor_accounts_entity_graph.sql",
    executionPhase = AFTER_TEST_METHOD
)
class CreditorAccountRepositoryIntegrationTest extends AbstractIntegrationTest {

    private static final short BUSINESS_UNIT_ID = 951;
    private static final long MAJOR_CREDITOR_ID = 950001L;
    private static final long CREDITOR_ACCOUNT_ID = 950010L;

    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    @Autowired
    private CreditorAccountRepository creditorAccountRepository;

    @SuppressWarnings("SpringJavaInjectionPointsAutowiringInspection")
    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    @JiraStory("PO-2882")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6299")
    void shouldKeepAssociationsLazyWhenNoEntityGraphIsUsed() {
        entityManager.clear();

        CreditorAccountEntity creditorAccount = entityManager.find(CreditorAccountEntity.class, CREDITOR_ACCOUNT_ID);
        PersistenceUnitUtil unitUtil = entityManagerFactory.getPersistenceUnitUtil();

        assertNotNull(creditorAccount);
        assertFalse(unitUtil.isLoaded(creditorAccount, "businessUnit"));
        assertFalse(unitUtil.isLoaded(creditorAccount, "majorCreditor"));
    }

    @Test
    @JiraStory("PO-2882")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6298")
    void shouldKeepAssociationsLazyForLiteEntityGraphFetch() {
        entityManager.clear();

        CreditorAccountEntity creditorAccount = creditorAccountRepository.findById(CREDITOR_ACCOUNT_ID).orElseThrow();
        PersistenceUnitUtil unitUtil = entityManagerFactory.getPersistenceUnitUtil();

        assertFalse(unitUtil.isLoaded(creditorAccount, "businessUnit"));
        assertFalse(unitUtil.isLoaded(creditorAccount, "majorCreditor"));
        assertEquals(BUSINESS_UNIT_ID, creditorAccount.getBusinessUnitId());
        assertEquals(MAJOR_CREDITOR_ID, creditorAccount.getMajorCreditorId());
    }

    @Test
    @JiraStory("PO-2882")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6300")
    void shouldLoadAssociationsForFullEntityGraphFetch() {
        entityManager.clear();

        CreditorAccountEntity creditorAccount = creditorAccountRepository
            .findFullByCreditorAccountId(CREDITOR_ACCOUNT_ID)
            .orElseThrow();
        PersistenceUnitUtil unitUtil = entityManagerFactory.getPersistenceUnitUtil();

        assertTrue(unitUtil.isLoaded(creditorAccount, "businessUnit"));
        assertTrue(unitUtil.isLoaded(creditorAccount, "majorCreditor"));
        assertNotNull(creditorAccount.getBusinessUnit());
        assertNotNull(creditorAccount.getMajorCreditor());
        assertEquals(BUSINESS_UNIT_ID, creditorAccount.getBusinessUnit().getBusinessUnitId());
        assertEquals(MAJOR_CREDITOR_ID, creditorAccount.getMajorCreditor().getMajorCreditorId());
    }

    @Test
    @Transactional
    @JiraStory("PO-2882")
    @JiraEpic("PO-304")
    void incrementVersionNumber_updatesMatchingAccount() {
        long versionBefore = creditorAccountRepository
            .findById(CREDITOR_ACCOUNT_ID).orElseThrow().getVersionNumber();

        int updated = creditorAccountRepository
            .incrementVersionNumber(CREDITOR_ACCOUNT_ID, versionBefore);

        entityManager.clear();

        assertEquals(1, updated);
        assertEquals(Long.valueOf(versionBefore + 1), creditorAccountRepository
            .findById(CREDITOR_ACCOUNT_ID).orElseThrow().getVersionNumber());
    }

    @Test
    @Transactional
    @JiraStory("PO-2882")
    @JiraEpic("PO-304")
    void incrementVersionNumber_rejectsStaleVersion() {
        long originalVersion = creditorAccountRepository
            .findById(CREDITOR_ACCOUNT_ID).orElseThrow().getVersionNumber();

        assertEquals(1, creditorAccountRepository
            .incrementVersionNumber(CREDITOR_ACCOUNT_ID, originalVersion));

        assertEquals(0, creditorAccountRepository
            .incrementVersionNumber(CREDITOR_ACCOUNT_ID, originalVersion));

        entityManager.clear();

        assertEquals(Long.valueOf(originalVersion + 1), creditorAccountRepository
            .findById(CREDITOR_ACCOUNT_ID).orElseThrow().getVersionNumber());
    }

    @Test
    @JiraStory("PO-2882")
    @JiraEpic("PO-304")
    @Transactional
    void incrementVersionNumber_returnsZeroForMissingAccount() {
        long missingAccountId = Long.MAX_VALUE;
        assertFalse(creditorAccountRepository.existsById(missingAccountId));

        int updated = creditorAccountRepository
            .incrementVersionNumber(missingAccountId, 1L);

        entityManager.clear();

        assertEquals(0, updated);
        assertFalse(creditorAccountRepository.existsById(missingAccountId));
    }

}
