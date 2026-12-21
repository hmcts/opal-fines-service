package uk.gov.hmcts.opal.testdata;

/**
 * Persists a test entity using the integration test's existing transaction.
 */
public interface TestDataPersistence {

    <T> T save(T entity);
}
