package uk.gov.hmcts.opal.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceUnitUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaEntity;
import uk.gov.hmcts.opal.entity.OpalLocalJusticeAreaType;
import uk.gov.hmcts.opal.entity.court.CourtLegacyEntity;
import uk.gov.hmcts.opal.release.Release1CEnabled;
import uk.gov.hmcts.opal.repository.jpa.CourtSpecs;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraEpic;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraStory;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.AFTER_TEST_METHOD;
import static org.springframework.test.context.jdbc.Sql.ExecutionPhase.BEFORE_TEST_METHOD;
import uk.hmcts.zephyr.automation.junit5.annotations.JiraTestKey;

@ActiveProfiles({"integration"})
@DisplayName("Court Repository Integration Tests")
@Sql(
    scripts = "classpath:db/insertData/insert_into_courts_entity_graph.sql",
    executionPhase = BEFORE_TEST_METHOD
)
@Sql(
    scripts = "classpath:db/deleteData/delete_from_courts_entity_graph.sql",
    executionPhase = AFTER_TEST_METHOD
)
class CourtRepositoryIntegrationTest extends AbstractIntegrationTest implements Release1CEnabled {

    private static final long COURT_ID = 951002L;
    private static final long PARENT_COURT_ID = 951001L;
    private static final short BUSINESS_UNIT_ID = 951;
    private static final short LOCAL_JUSTICE_AREA_ID = 951;

    @Autowired
    private CourtRepository courtRepository;

    @Autowired
    private CourtLiteRepository courtLiteRepository;

    @Autowired
    private OpalLocalJusticeAreaRepository opalLocalJusticeAreaRepository;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @PersistenceContext
    private EntityManager entityManager;

    private PersistenceUnitUtil unitUtil;

    @BeforeEach
    void setUp() {
        entityManager.clear();
        unitUtil = entityManagerFactory.getPersistenceUnitUtil();
    }

    @Test
    @Transactional
    @JiraStory("PO-10738")
    @JiraEpic("PO-9031")
    void courtAssociation_readsLjaFromLegacyTable() {
        opalLocalJusticeAreaRepository.saveAndFlush(OpalLocalJusticeAreaEntity.builder()
            .localJusticeAreaId(LOCAL_JUSTICE_AREA_ID)
            .name("Opal Court LJA")
            .addressLine1("Opal Court Address")
            .ljaType(OpalLocalJusticeAreaType.LJA)
            .build());
        entityManager.clear();

        CourtLegacyEntity court = courtRepository.findById(COURT_ID).orElseThrow();

        assertEquals(LOCAL_JUSTICE_AREA_ID, court.getLocalJusticeArea().getLocalJusticeAreaId());
        assertEquals("Court Graph LJA", court.getLocalJusticeArea().getName());
    }

    @Test
    @JiraStory("PO-2885")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6295")
    void shouldKeepAssociationsLazyWhenNoEntityGraphIsUsed() {
        CourtLegacyEntity court = entityManager.find(CourtLegacyEntity.class, COURT_ID);

        assertAll(
            () -> assertNotNull(court),
            () -> assertFalse(unitUtil.isLoaded(court, "businessUnit")),
            () -> assertFalse(unitUtil.isLoaded(court, "localJusticeArea")),
            () -> assertFalse(unitUtil.isLoaded(court, "parentCourt"))
        );
    }

    @Test
    @JiraStory("PO-2885")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6296")
    void shouldKeepAssociationsLazyWhenLiteEntityGraphIsUsedForDirectFetch() {
        CourtLegacyEntity court = courtLiteRepository.findById(COURT_ID).orElseThrow();

        assertAssociationsRemainLazy(court);
    }

    @Test
    @JiraStory("PO-2885")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6293")
    void shouldKeepAssociationsLazyWhenLiteEntityGraphIsUsedForSpecificationFetch() {
        Page<CourtLegacyEntity> page = courtLiteRepository.findBy(
            CourtSpecs.equalsCourtId(COURT_ID),
            ffq -> ffq.page(Pageable.unpaged())
        );
        CourtLegacyEntity court = page.getContent().getFirst();

        assertEquals(1, page.getContent().size());
        assertAssociationsRemainLazy(court);
    }

    @Test
    @JiraStory("PO-2885")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6297")
    void shouldLoadFullEntityGraphForDirectFetch() {
        CourtLegacyEntity court = courtRepository.findById(COURT_ID).orElseThrow();

        assertAll(
            () -> assertTrue(unitUtil.isLoaded(court, "businessUnit")),
            () -> assertTrue(unitUtil.isLoaded(court, "localJusticeArea")),
            () -> assertTrue(unitUtil.isLoaded(court, "parentCourt")),
            () -> assertEquals(BUSINESS_UNIT_ID, court.getBusinessUnit().getBusinessUnitId()),
            () -> assertEquals(LOCAL_JUSTICE_AREA_ID, court.getLocalJusticeArea().getLocalJusticeAreaId()),
            () -> assertEquals(PARENT_COURT_ID, court.getParentCourt().getCourtId())
        );
    }

    @Test
    @JiraStory("PO-2885")
    @JiraEpic("PO-304")
    @JiraTestKey("PO-6294")
    void shouldLoadFullEntityGraphForSpecificationFetch() {
        Page<CourtLegacyEntity> page = courtRepository.findBy(
            CourtSpecs.equalsCourtId(COURT_ID),
            ffq -> ffq.page(Pageable.unpaged())
        );
        CourtLegacyEntity court = page.getContent().getFirst();

        assertAll(
            () -> assertEquals(1, page.getContent().size()),
            () -> assertTrue(unitUtil.isLoaded(court, "businessUnit")),
            () -> assertTrue(unitUtil.isLoaded(court, "localJusticeArea")),
            () -> assertTrue(unitUtil.isLoaded(court, "parentCourt"))
        );
    }

    private void assertAssociationsRemainLazy(CourtLegacyEntity court) {
        assertAll(
            () -> assertFalse(unitUtil.isLoaded(court, "businessUnit")),
            () -> assertFalse(unitUtil.isLoaded(court, "localJusticeArea")),
            () -> assertFalse(unitUtil.isLoaded(court, "parentCourt"))
        );
    }
}
