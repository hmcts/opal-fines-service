package uk.gov.hmcts.opal.testdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.entity.DocumentEntity;

class TestDataTest {

    @Test
    void disabledInsertsReturnTheObjectWithoutCallingPersistence() {
        assumeFalse(TestData.DATABASE_INSERTS_ENABLED);
        RecordingPersistence persistence = new RecordingPersistence();
        TestData data = new TestData(persistence);
        DocumentEntity document = new DocumentEntity();

        assertThat(data.save(document)).isSameAs(document);
        assertThat(persistence.saved).isEmpty();
    }

    @Test
    void disabledInsertsNeedNoDatabaseAdapter() {
        assumeFalse(TestData.DATABASE_INSERTS_ENABLED);
        DocumentEntity document = new DocumentEntity();

        assertThat(new TestData().save(document)).isSameAs(document);
    }

    @Test
    void enabledInsertsUseTheSuppliedPersistenceAdapter() {
        assumeTrue(TestData.DATABASE_INSERTS_ENABLED);
        RecordingPersistence persistence = new RecordingPersistence();
        DocumentEntity document = new DocumentEntity();

        assertThat(new TestData(persistence).save(document)).isSameAs(document);
        assertThat(persistence.saved).containsExactly(document);
    }

    @Test
    void enabledInsertsRequireAnAdapter() {
        assumeTrue(TestData.DATABASE_INSERTS_ENABLED);
        assertThatThrownBy(TestData::new)
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("persistence adapter");
    }

    @Test
    void canonicalFixturesAreFreshAndCustomisingOneDoesNotChangeAnother() {
        DocumentEntity first = DocumentTestData.builder().build();
        DocumentEntity second = DocumentTestData.builder().build();

        assertThat(first).isNotSameAs(second);
        first.setDocumentName("Changed fixture");

        assertThat(second.getDocumentName()).isNull();
        assertThat(DocumentTestData.builder().build()).isEqualTo(second);
    }

    @Test
    void defaultConfigurationUsesTheJvmSetting() {
        RecordingPersistence persistence = new RecordingPersistence();
        DocumentEntity document = DocumentTestData.builder().build();

        new TestData(persistence).save(document);

        if (Boolean.getBoolean(TestData.DATABASE_INSERTS_PROPERTY)) {
            assertThat(persistence.saved).containsExactly(document);
        } else {
            assertThat(persistence.saved).isEmpty();
        }
    }

    @Test
    void documentInstanceIdMatchesTheInsertMode() {
        Long id = DocumentInstanceTestData.builder().build().getDocumentInstanceId();

        if (Boolean.getBoolean(TestData.DATABASE_INSERTS_PROPERTY)) {
            assertThat(id).isNull();
        } else {
            assertThat(id).isEqualTo(456L);
        }
    }

    private static final class RecordingPersistence implements TestDataPersistence {

        private final List<Object> saved = new ArrayList<>();

        @Override
        public <T> T save(T entity) {
            saved.add(entity);
            return entity;
        }
    }
}
