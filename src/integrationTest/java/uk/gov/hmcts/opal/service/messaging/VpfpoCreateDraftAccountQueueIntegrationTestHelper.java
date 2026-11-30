package uk.gov.hmcts.opal.service.messaging;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Example;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import uk.gov.hmcts.opal.dto.DraftAccountMapping;
import uk.gov.hmcts.opal.dto.ToJsonString;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.entity.draft.DraftAccountSource;
import uk.gov.hmcts.opal.entity.draft.DraftAccountStatus;
import uk.gov.hmcts.opal.entity.draft.DraftAccountType;
import uk.gov.hmcts.opal.repository.DraftAccountRepository;
import uk.gov.hmcts.opal.repository.OpalLocalJusticeAreaRepository;
import uk.gov.hmcts.opal.repository.jpa.DraftAccountSpecs;

@Service
public class VpfpoCreateDraftAccountQueueIntegrationTestHelper {

    private static final Short LJA_CODE = 31801;
    private static final Short BUSINESS_UNIT_ID = 31901;
    private static final Long ENFORCING_COURT_ID = 991032220001L;
    private static final Long NEW_SOURCE_REFERENCE = 991032240010L;
    private static final Set<Short> FIXTURE_BUSINESS_UNIT_IDS = Set.of(
        (short) 31901, (short) 31902, (short) 31903, (short) 31904, (short) 31905);
    private static final long SEEDED_DRAFT_ACCOUNT_COUNT = 2;

    private final DraftAccountRepository draftAccountRepository;
    private final OpalLocalJusticeAreaRepository localJusticeAreaRepository;

    public VpfpoCreateDraftAccountQueueIntegrationTestHelper(DraftAccountRepository draftAccountRepository,
                                                           OpalLocalJusticeAreaRepository localJusticeAreaRepository) {

        this.draftAccountRepository = draftAccountRepository;
        this.localJusticeAreaRepository = localJusticeAreaRepository;
    }

    public List<DraftAccountEntity> findDraftAccountsForRegistration(DraftAccountSource source, Long sourceReference) {
        return draftAccountRepository.findAll(Example.of(DraftAccountEntity.builder()
            .source(source)
            .sourceReference(sourceReference)
            .build()));
    }

    public DraftAccountEntity findDraftAccountForRegistration(DraftAccountSource source, Long sourceReference) {
        List<DraftAccountEntity> drafts = findDraftAccountsForRegistration(source, sourceReference);
        assertThat(drafts).as("Drafts for source %s and reference %s", source, sourceReference).hasSize(1);
        return drafts.getFirst();
    }

    public int countDraftAccountsCreatedForRegistration() {
        return countDraftAccountsForRegistration(DraftAccountSource.VPFPO, NEW_SOURCE_REFERENCE);
    }

    public int countDraftAccountsForRegistration(DraftAccountSource source, Long sourceReference) {
        return findDraftAccountsForRegistration(source, sourceReference).size();
    }

    public long countFixtureDraftAccounts() {
        return draftAccountRepository.count(
            DraftAccountSpecs.equalsAnyBusinessUnitId(FIXTURE_BUSINESS_UNIT_IDS).orElseThrow());
    }

    public void assertNoSideEffects() {
        assertThat(countDraftAccountsCreatedForRegistration()).isZero();
        assertThat(countFixtureDraftAccounts()).isEqualTo(SEEDED_DRAFT_ACCOUNT_COUNT);
    }

    public void assertSideEffects() {
        assertSideEffects(NEW_SOURCE_REFERENCE, BUSINESS_UNIT_ID, ENFORCING_COURT_ID);
    }

    public void assertSideEffects(Long sourceReference, Short expectedBusinessUnitId, Long expectedEnforcingCourtId) {
        DraftAccountEntity draft = findDraftAccountForRegistration(DraftAccountSource.VPFPO, sourceReference);
        assertThat(countFixtureDraftAccounts()).isEqualTo(SEEDED_DRAFT_ACCOUNT_COUNT + 1);
        assertThat(draft.getDraftAccountId()).isNotNull();
        assertThat(draft.getBusinessUnit().getBusinessUnitId()).isEqualTo(expectedBusinessUnitId);
        assertThat(draft.getAccountType()).isEqualTo(DraftAccountType.FIXED_PENALTY);
        assertThat(draft.getAccountStatus()).isEqualTo(DraftAccountStatus.SUBMITTED);
        assertThat(draft.getSource()).isEqualTo(DraftAccountSource.VPFPO);
        assertThat(draft.getSourceReference()).isEqualTo(sourceReference);
        assertThat(draft.getCreatedDate()).isNotNull();
        assertThat(draft.getAccountStatusDate()).isNotNull();
        assertThat(draft.getSubmittedBy()).isNotBlank();
        assertThat(draft.getSubmittedByName()).isNotBlank();
        assertThat(draft.getAccountId()).isNull();

        JsonNode account = ToJsonString.toJsonNode(draft.getAccount());
        assertThat(account.path("enforcement_court_id").isIntegralNumber()).isTrue();
        assertThat(account.path("enforcement_court_id").longValue()).isEqualTo(expectedEnforcingCourtId);
        assertThat(account.path("account_type").asString()).isEqualTo("Fixed Penalty");

        JsonNode snapshot = ToJsonString.toJsonNode(draft.getAccountSnapshot());
        String defendantName = account.path("defendant").path("surname").asString()
            + ", " + account.path("defendant").path("forenames").asString();
        assertThat(snapshot.path("defendant_name").asString()).isEqualTo(defendantName);
        assertThat(snapshot.path("date_of_birth")).isEqualTo(account.path("defendant").path("dob"));
        assertThat(snapshot.path("account_type").asString()).isEqualTo("Fixed Penalty");
        assertThat(snapshot.path("business_unit_name").asString())
            .isEqualTo(draft.getBusinessUnit().getBusinessUnitName());
        assertThat(snapshot.path("submitted_by").asString()).isEqualTo(draft.getSubmittedBy());
        assertThat(snapshot.path("submitted_by_name").asString()).isEqualTo(draft.getSubmittedByName());
    }

    public void assertDraftAccountUnchanged(DraftAccountEntity expected) {
        DraftAccountEntity actual = draftAccountRepository.findById(expected.getDraftAccountId()).orElseThrow();
        assertThat(actual.getBusinessUnit().getBusinessUnitId())
            .isEqualTo(expected.getBusinessUnit().getBusinessUnitId());
        assertThat(actual).usingRecursiveComparison().ignoringFields("businessUnit").isEqualTo(expected);
    }

    public void assertDraftAccountMapping() {
        assertDraftAccountMapping(LJA_CODE, BUSINESS_UNIT_ID, ENFORCING_COURT_ID);
    }

    public void assertDraftAccountMapping(Short ljaCode, Short expectedBusinessUnitId, Long expectedEnforcingCourtId) {
        assertThat(localJusticeAreaRepository.findDraftAccountMappingByLjaCode(ljaCode))
            .contains(new DraftAccountMapping(expectedBusinessUnitId, expectedEnforcingCourtId));
    }

    public void assertNoDraftAccountMapping(Short ljaCode) {
        assertThat(localJusticeAreaRepository.findDraftAccountMappingByLjaCode(ljaCode)).isEmpty();
    }
}
