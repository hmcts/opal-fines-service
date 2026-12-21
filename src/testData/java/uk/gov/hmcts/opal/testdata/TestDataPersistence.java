package uk.gov.hmcts.opal.testdata;

/**
 * Persists a fixture using the integration test's existing transaction.
 */
public interface TestDataPersistence {

    <T> T save(T entity);
}
