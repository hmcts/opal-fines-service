package uk.gov.hmcts.opal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.annotation.Rollback;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitType;
import uk.gov.hmcts.opal.entity.defendantaccount.AssociationType;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.testdata.BusinessUnitTestData;
import uk.gov.hmcts.opal.testdata.CreditorDocumentScenario;
import uk.gov.hmcts.opal.testdata.EntityManagerTestDataPersistence;
import uk.gov.hmcts.opal.testdata.PartyTestData;
import uk.gov.hmcts.opal.testdata.TestData;

@DisplayName("Defendant Account Repository Integration Tests")
@Transactional
@Rollback
class DefendantAccountRepositoryIntegrationTest extends AbstractIntegrationTest {

    @PersistenceContext
    private EntityManager entityManager;

    private EntityManagerTestDataPersistence persistence;
    private TestData data;
    private BusinessUnitEntity businessUnit;

    @BeforeEach
    void setUp() {
        persistence = new EntityManagerTestDataPersistence(entityManager);
        data = new TestData(persistence);
        businessUnit = data.save(BusinessUnitTestData.builder()
            .businessUnitName("Debtor Party Test Unit").businessUnitCode("DPT")
            .businessUnitType(BusinessUnitType.AREA).welshLanguage(false).build());
    }

    @Test
    void loadsDebtorPartyLazily() {
        DefendantAccountEntity defendantAccountEntity = account("FIRST");
        associate(defendantAccountEntity, "Nondebtor Defendant", AssociationType.DEFENDANT, false);
        final PartyEntity guardian = associate(
            defendantAccountEntity, "Debtor Guardian", AssociationType.PARENT_GUARDIAN, true);
        persistence.flushAndClear();

        DefendantAccountEntity account = entityManager.find(
            DefendantAccountEntity.class, defendantAccountEntity.getDefendantAccountId());
        PartyEntity debtorParty = account.getDebtorParty();

        assertThat(Hibernate.isInitialized(debtorParty)).isFalse();
        assertThat(debtorParty.getSurname()).isEqualTo("Debtor Guardian");
        assertThat(debtorParty.getPartyId()).isEqualTo(guardian.getPartyId());
        assertThat(Hibernate.isInitialized(debtorParty)).isTrue();
    }

    @Test
    void selectsDebtorForTheSameAccount() {
        DefendantAccountEntity first = account("FIRST");
        associate(first, "Debtor Guardian", AssociationType.PARENT_GUARDIAN, true);
        DefendantAccountEntity other = account("OTHER");
        PartyEntity debtor = associate(other, "Other Debtor", AssociationType.DEFENDANT, true);
        persistence.flushAndClear();

        DefendantAccountEntity account = entityManager.find(
            DefendantAccountEntity.class, other.getDefendantAccountId());

        assertThat(account.getDebtorParty().getPartyId()).isEqualTo(debtor.getPartyId());
        assertThat(account.getDebtorParty().getSurname()).isEqualTo("Other Debtor");
    }

    @Test
    void returnsNullWhenNoPartyIsTheDebtor() {
        DefendantAccountEntity defendantAccountEntity = account("NONE");
        associate(defendantAccountEntity, "Nondebtor Party", AssociationType.DEFENDANT, false);
        persistence.flushAndClear();

        DefendantAccountEntity account = entityManager.find(
            DefendantAccountEntity.class, defendantAccountEntity.getDefendantAccountId());

        assertThat(account.getDebtorParty()).isNull();
    }

    @Test
    void rejectsMultipleDebtorsForAnAccount() {
        DefendantAccountEntity defendantAccountEntity = account("DUPLICATE");
        associate(defendantAccountEntity, "First Debtor", AssociationType.DEFENDANT, true);
        associate(defendantAccountEntity, "Second Debtor", AssociationType.PARENT_GUARDIAN, true);
        persistence.flushAndClear();

        assertThatThrownBy(() -> entityManager.find(
            DefendantAccountEntity.class, defendantAccountEntity.getDefendantAccountId()))
            .isInstanceOf(PersistenceException.class)
            .hasMessageContaining("more than one row returned by a subquery used as an expression");
    }

    private DefendantAccountEntity account(String number) {
        return CreditorDocumentScenario.account(data, businessUnit, number, "100.00", "0.00", "100.00");
    }

    private PartyEntity associate(DefendantAccountEntity account, String surname,
        AssociationType type, boolean debtor) {
        PartyEntity party = data.save(PartyTestData.builder().surname(surname).build());
        CreditorDocumentScenario.associate(data, account, party, type, debtor);
        return party;
    }

}
