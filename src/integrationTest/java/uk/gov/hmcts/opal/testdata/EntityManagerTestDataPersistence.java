package uk.gov.hmcts.opal.testdata;

import jakarta.persistence.EntityManager;

/**
 * Saves shared document fixtures in the integration test's existing transaction.
 */
public final class EntityManagerTestDataPersistence implements TestDataPersistence {

    private final EntityManager entityManager;

    public EntityManagerTestDataPersistence(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public <T> T save(T entity) {
        return entityManager.merge(entity);
    }
}
