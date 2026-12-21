package uk.gov.hmcts.opal.testdata;

import java.util.Objects;

/**
 * Controls test entity persistence without requiring a database for object-only tests.
 */
public final class TestData {

    public static final String DATABASE_INSERTS_PROPERTY = "testData.databaseInsertsEnabled";
    public static final boolean DATABASE_INSERTS_ENABLED = readDatabaseInsertsEnabled();

    private final TestDataPersistence persistence;

    public TestData() {
        this(null);
    }

    public TestData(TestDataPersistence persistence) {
        if (DATABASE_INSERTS_ENABLED && persistence == null) {
            throw new IllegalStateException("Database inserts require a TestData persistence adapter");
        }
        this.persistence = persistence;
    }

    public <T> T save(T entity) {
        Objects.requireNonNull(entity, "Test entity must not be null");
        return DATABASE_INSERTS_ENABLED ? persistence.save(entity) : entity;
    }

    private static boolean readDatabaseInsertsEnabled() {
        String value = System.getProperty(DATABASE_INSERTS_PROPERTY, "false");
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw new IllegalArgumentException(DATABASE_INSERTS_PROPERTY + " must be true or false");
        }
        return Boolean.parseBoolean(value);
    }
}
