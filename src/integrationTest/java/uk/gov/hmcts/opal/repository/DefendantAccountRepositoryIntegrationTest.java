package uk.gov.hmcts.opal.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.PersistenceException;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.AbstractIntegrationTest;
import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;

@DisplayName("Defendant Account Repository Integration Tests")
@Transactional
@Sql("classpath:db/insertData/insert_defendant_account_debtor_party.sql")
class DefendantAccountRepositoryIntegrationTest extends AbstractIntegrationTest {

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void loadsDebtorPartyLazily() {
        DefendantAccountEntity account = entityManager.find(DefendantAccountEntity.class, 970010L);

        PartyEntity debtorParty = account.getDebtorParty();

        assertThat(Hibernate.isInitialized(debtorParty)).isFalse();
        assertThat(debtorParty.getSurname()).isEqualTo("Debtor Guardian");
        assertThat(debtorParty.getPartyId()).isEqualTo(970021L);
        assertThat(Hibernate.isInitialized(debtorParty)).isTrue();
    }

    @Test
    void selectsDebtorForTheSameAccount() {
        DefendantAccountEntity account = entityManager.find(DefendantAccountEntity.class, 970013L);

        assertThat(account.getDebtorParty().getPartyId()).isEqualTo(970025L);
        assertThat(account.getDebtorParty().getSurname()).isEqualTo("Other Debtor");
    }

    @Test
    void returnsNullWhenNoPartyIsTheDebtor() {
        DefendantAccountEntity account = entityManager.find(DefendantAccountEntity.class, 970011L);

        assertThat(account.getDebtorParty()).isNull();
    }

    @Test
    void rejectsMultipleDebtorsForAnAccount() {
        assertThatThrownBy(() -> entityManager.find(DefendantAccountEntity.class, 970012L))
            .isInstanceOf(PersistenceException.class)
            .hasMessageContaining("more than one row returned by a subquery used as an expression");
    }
}
