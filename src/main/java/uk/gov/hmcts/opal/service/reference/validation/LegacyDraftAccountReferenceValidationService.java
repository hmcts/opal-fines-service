package uk.gov.hmcts.opal.service.reference.validation;

import static uk.gov.hmcts.opal.util.JsonPathUtil.safeReadLong;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.entity.LocalJusticeAreaLegacyEntity;
import uk.gov.hmcts.opal.entity.LocalJusticeAreaTypeLegacy;
import uk.gov.hmcts.opal.repository.CourtLiteRepository;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.LocalJusticeAreaLegacyRepository;
import uk.gov.hmcts.opal.repository.OffenceRepository;
import uk.gov.hmcts.opal.repository.ProsecutorLegacyRepository;
import uk.gov.hmcts.opal.repository.ResultLegacyRepository;
import uk.gov.hmcts.opal.util.JsonPathUtil.DocContext;

@Service
@RequiredArgsConstructor
public class LegacyDraftAccountReferenceValidationService extends AbstractDraftAccountReferenceValidationService {
    private final OpalDraftAccountReferenceValidationService opalService;
    private final CourtLiteRepository courtLiteRepository;
    private final OffenceRepository offenceRepository;
    private final ResultLegacyRepository resultRepository;
    private final CreditorAccountRepository creditorAccountRepository;
    private final LocalJusticeAreaLegacyRepository localJusticeAreaLegacyRepository;
    private final ProsecutorLegacyRepository prosecutorLegacyRepository;

    // Created in PO-10909 - Subsequent tickets will move each method over to use legacy repositories incrementally

    @Override
    void validateEnforcementCourt(DocContext docContext, List<String> failures) {
        opalService.validateEnforcementCourt(docContext, failures);
    }

    @Override
    CourtLiteRepository courtLiteRepository() {
        return courtLiteRepository;
    }

    @Override
    String offenceIdentifierField() {
        return "offence_id";
    }

    @Override
    String readOffenceIdentifier(DocContext docContext, String offencePath) {
        Long offenceId = safeReadLong(docContext, offencePath + "." + offenceIdentifierField());
        return offenceId == null ? null : offenceId.toString();
    }

    @Override
    Optional<String> validateOffenceReference(String identifier, Short businessUnitId, String offenceDisplayPath) {
        Long offenceId = Long.valueOf(identifier);
        boolean exists = offenceRepository.existsByOffenceIdAvailableToBusinessUnit(offenceId, businessUnitId);
        return exists ? Optional.empty()
            : Optional.of(offenceDisplayPath + ".offence_id: offence id " + identifier + " does not exist");
    }

    @Override
    CreditorAccountRepository creditorAccountRepository() {
        return creditorAccountRepository;
    }

    @Override
    Optional<ResultView> lookupResult(String resultId) {
        return resultRepository.findById(resultId).map(result -> new ResultView(
            result.isActive(), result.isImposition(), result.isEnforcement(), result.getImpositionCreditor()));
    }

    @Override
    Optional<String> findLocalJusticeAreaName(String localJusticeAreaKey) {
        return findName(localJusticeAreaKey, id -> localJusticeAreaLegacyRepository.findById(id)
                .filter(area -> area.getLjaType() == LocalJusticeAreaTypeLegacy.LJA
                    || area.getLjaType() == LocalJusticeAreaTypeLegacy.CRWCRT),
            LocalJusticeAreaLegacyEntity::getName);
    }

    @Override
    Optional<String> findProsecutorName(String prosecutorCode) {
        return findName(prosecutorCode, prosecutorLegacyRepository::findById,
            prosecutor -> prosecutor.getName());
    }

    private <T> Optional<String> findName(String key, java.util.function.Function<Short, Optional<T>> lookup,
                                          java.util.function.Function<T, String> name) {
        try {
            return lookup.apply(Short.valueOf(key)).map(name);
        } catch (NumberFormatException ignored) {
            return Optional.empty();
        }
    }
}
