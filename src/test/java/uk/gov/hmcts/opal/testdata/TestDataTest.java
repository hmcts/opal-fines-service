package uk.gov.hmcts.opal.testdata;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.opal.entity.DocumentEntity;
import uk.gov.hmcts.opal.entity.PartyEntity;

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
    void documentEntitiesAreIndependent() {
        DocumentEntity first = DocumentTestData.builder().build();
        DocumentEntity second = DocumentTestData.builder().build();

        assertThat(first).isNotSameAs(second);
        first.setDocumentName("Changed document");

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

    @Test
    void generatedEntityIdsMatchTheInsertMode() {
        assertGeneratedId("party", PartyTestData.builder().build().getPartyId(), 456L);
        assertGeneratedId("alias", AliasTestData.builder().build().getAliasId(), 1L);
        assertGeneratedId("defendant account", DefendantAccountTestData.builder().build()
            .getDefendantAccountId(), 123L);
        assertGeneratedId("creditor account", CreditorAccountTestData.builder().build().getCreditorAccountId(), 123L);
        assertGeneratedId("imposition", ImpositionTestData.builder().build().getImpositionId(), 123L);
        assertGeneratedId("major creditor", MajorCreditorTestData.builder().build().getMajorCreditorId(), 123L);
        assertGeneratedId("offence", OffenceLegacyTestData.builder().build().getOffenceId(), 789L);
        assertGeneratedId("court", CourtLegacyTestData.builder().build().getCourtId(), 551001L);
        assertGeneratedId("account party", DefendantAccountPartiesTestData.builder().build()
            .getDefendantAccountPartyId(), 1L);
    }

    @Test
    void assignedKeysRemainAvailableInBothModes() {
        Short businessUnitId = BusinessUnitTestData.builder().build().getBusinessUnitId();
        String resultId = ResultLegacyTestData.builder().build().getResultId();

        if (Boolean.getBoolean(TestData.DATABASE_INSERTS_PROPERTY)) {
            assertThat(businessUnitId).isNegative();
            assertThat(resultId).hasSize(6).startsWith("~");
        } else {
            assertThat(businessUnitId).isEqualTo((short) 55);
            assertThat(resultId).isEqualTo("TEST");
        }
        assertThat(DebtorDetailTestData.builder().build().getPartyId()).isEqualTo(456L);
    }

    @Test
    void parallelFactoriesAllocateDistinctAssignedKeys() {
        assumeTrue(TestData.DATABASE_INSERTS_ENABLED);
        List<Short> businessUnitIds = IntStream.range(0, 128).parallel()
            .mapToObj(index -> BusinessUnitTestData.builder().build().getBusinessUnitId()).toList();
        List<String> results = IntStream.range(0, 128).parallel()
            .mapToObj(index -> ResultLegacyTestData.builder().build().getResultId()).toList();

        assertThat(businessUnitIds).doesNotHaveDuplicates().allSatisfy(id -> assertThat(id).isNegative());
        assertThat(results).doesNotHaveDuplicates().allSatisfy(id -> assertThat(id).hasSize(6));
    }

    @Test
    void organisationPartyKeepsAddressDefaultsWithoutPersonNames() {
        PartyEntity organisation = PartyTestData.organisationBuilder().build();

        assertThat(organisation.isOrganisation()).isTrue();
        assertThat(organisation.getFullName()).isEqualTo("Test creditor");
        assertThat(organisation.getTitle()).isNull();
        assertThat(organisation.getForenames()).isNull();
        assertThat(organisation.getSurname()).isNull();
        assertThat(organisation.getAddressLine1()).isEqualTo("Line 1");
        assertGeneratedId("organisation party", organisation.getPartyId(), 456L);
    }

    private void assertGeneratedId(String name, Long id, long fixedId) {
        if (Boolean.getBoolean(TestData.DATABASE_INSERTS_PROPERTY)) {
            assertThat(id).as(name).isNull();
        } else {
            assertThat(id).as(name).isEqualTo(fixedId);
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
