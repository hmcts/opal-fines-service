package uk.gov.hmcts.opal.service.reference.validation;

import static uk.gov.hmcts.opal.util.JsonPathUtil.createDocContext;
import static uk.gov.hmcts.opal.util.JsonPathUtil.safeReadList;
import static uk.gov.hmcts.opal.util.JsonPathUtil.safeReadLong;
import static uk.gov.hmcts.opal.util.JsonPathUtil.safeReadString;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountType;
import uk.gov.hmcts.opal.entity.defendantaccount.OriginatorType;
import uk.gov.hmcts.opal.entity.draft.DraftAccountType;
import uk.gov.hmcts.opal.entity.result.ImpositionCreditor;
import uk.gov.hmcts.opal.exception.InvalidReferenceValidationException;
import uk.gov.hmcts.opal.exception.JsonSchemaValidationException;
import uk.gov.hmcts.opal.repository.CourtLiteRepository;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.util.JsonPathUtil;

abstract class AbstractDraftAccountReferenceValidationService implements DraftAccountReferenceValidationService {

    private static final String ROOT_PATH = "$";
    private static final String DOES_NOT_EXIST = " does not exist";
    private static final String RESULT_ID_PREFIX = ".result_id: result id ";
    private static final String IS_NOT_AN_ENFORCEMENT_RESULT = " is not an enforcement result";
    private static final String IS_NOT_AN_ACTIVE_RESULT = " is not an active result";

    @Transactional(readOnly = true)
    @Override
    public void validateReferences(Short businessUnitId, String accountJson) {
        JsonPathUtil.DocContext docContext;
        try {
            docContext = createDocContext(accountJson, "DraftAccountReferenceValidationService");
        } catch (IllegalArgumentException ex) {
            throw new JsonSchemaValidationException("Unable to parse draft account JSON: " + ex.getMessage(), ex);
        }

        List<String> failures = new ArrayList<>();

        validateEnforcementCourt(docContext, failures);
        validateOffences(businessUnitId, docContext, failures);
        validatePaymentTermsEnforcements(docContext, failures);
        validateOriginator(docContext, failures);

        if (!failures.isEmpty()) {
            throw new InvalidReferenceValidationException(buildFailureMessage(failures));
        }
    }

    private String buildFailureMessage(List<String> failures) {
        StringBuilder message = new StringBuilder("Draft account reference validation failed with ")
            .append(failures.size())
            .append(" error(s):");
        for (String failure : failures) {
            message.append("\n - ").append(failure);
        }
        return message.toString();
    }

    abstract void validateEnforcementCourt(JsonPathUtil.DocContext docContext, List<String> failures);

    abstract CourtLiteRepository courtLiteRepository();

    abstract String offenceIdentifierField();

    String readOffenceIdentifier(JsonPathUtil.DocContext docContext, String offencePath) {
        return safeReadString(docContext, offencePath + "." + offenceIdentifierField(), null);
    }

    abstract Optional<String> validateOffenceReference(String identifier, Short businessUnitId,
                                                       String offenceDisplayPath);

    abstract CreditorAccountRepository creditorAccountRepository();

    abstract Optional<ResultView> lookupResult(String resultId);

    abstract Optional<String> findLocalJusticeAreaName(String localJusticeAreaKey);

    abstract Optional<String> findProsecutorName(String prosecutorCode);

    record ResultView(boolean active, boolean imposition, boolean enforcement, ImpositionCreditor impositionCreditor) {
    }

    void validateOffences(Short businessUnitId, JsonPathUtil.DocContext docContext, List<String> failures) {
        List<?> offences = safeReadList(docContext, ROOT_PATH + ".offences");
        if (offences == null) {
            return;
        }

        Map<String, Optional<ResultView>> resultCache = new HashMap<>();
        for (int offenceIndex = 0; offenceIndex < offences.size(); offenceIndex++) {
            String offencePath = ROOT_PATH + ".offences[" + offenceIndex + "]";
            String offenceDisplayPath = "account.offences[" + offenceIndex + "]";

            String identifierPath = offencePath + "." + offenceIdentifierField();
            String identifier = readOffenceIdentifier(docContext, offencePath);
            if (docContext.readOrNull(identifierPath) == null) {
                failures.add(offenceDisplayPath + "." + offenceIdentifierField() + ": is required");
            } else if (identifier != null) {
                validateOffenceReference(identifier, businessUnitId, offenceDisplayPath).ifPresent(failures::add);
            }

            Long imposingCourtId = safeReadLong(docContext, offencePath + ".imposing_court_id");
            if (imposingCourtId != null && !courtLiteRepository().existsById(imposingCourtId)) {
                failures.add(offencePath + ".imposing_court_id: court id " + imposingCourtId + DOES_NOT_EXIST);
            }

            List<?> impositions = safeReadList(docContext, offencePath + ".impositions");
            if (impositions == null) {
                continue;
            }

            for (int impositionIndex = 0; impositionIndex < impositions.size(); impositionIndex++) {
                String impositionPath = offencePath + ".impositions[" + impositionIndex + "]";
                String resultId = safeReadString(docContext, impositionPath + ".result_id", null);
                Optional<ResultView> result = findResult(resultId, resultCache);
                if (resultId != null && result.isEmpty()) {
                    failures.add(impositionPath + ".result_id: result id " + resultId + DOES_NOT_EXIST);
                    continue;
                }
                result.ifPresent(resultView -> {
                    if (validateImpositionResult(resultId, impositionPath + ".result_id", resultView, failures)) {
                        validateImpositionCreditor(businessUnitId, docContext, impositionPath,
                            resultView.impositionCreditor(), failures);
                    }
                });
            }
        }
    }

    void validatePaymentTermsEnforcements(JsonPathUtil.DocContext docContext, List<String> failures) {
        Map<String, Optional<ResultView>> resultCache = new HashMap<>();
        List<?> enforcements = safeReadList(docContext, ROOT_PATH + ".payment_terms.enforcements");
        if (enforcements == null) {
            return;
        }

        for (int enforcementIndex = 0; enforcementIndex < enforcements.size(); enforcementIndex++) {
            String enforcementPath = ROOT_PATH + ".payment_terms.enforcements[" + enforcementIndex + "]";
            String resultId = safeReadString(docContext, enforcementPath + ".result_id", null);
            if (resultId != null) {
                Optional<ResultView> result = findResult(resultId, resultCache);
                if (result.isEmpty()) {
                    failures.add(enforcementPath + RESULT_ID_PREFIX + resultId + DOES_NOT_EXIST);
                } else if (!result.get().enforcement()) {
                    failures.add(enforcementPath + RESULT_ID_PREFIX + resultId + IS_NOT_AN_ENFORCEMENT_RESULT);
                } else if (!result.get().active()) {
                    failures.add(enforcementPath + RESULT_ID_PREFIX + resultId + IS_NOT_AN_ACTIVE_RESULT);
                }
            }
        }
    }

    private Optional<ResultView> findResult(String resultId, Map<String, Optional<ResultView>> resultCache) {
        if (resultId == null) {
            return Optional.empty();
        }
        return resultCache.computeIfAbsent(resultId, this::lookupResult);
    }

    private boolean validateImpositionResult(String resultId, String resultPath, ResultView result,
                                              List<String> failures) {
        boolean valid = true;
        if (!result.imposition()) {
            failures.add(resultPath + ": result id " + resultId + " is not an imposition result");
            valid = false;
        }
        if (!result.active()) {
            failures.add(resultPath + ": result id " + resultId + " is not active");
            valid = false;
        }
        return valid;
    }

    private void validateImpositionCreditor(Short businessUnitId, JsonPathUtil.DocContext docContext,
                                             String impositionPath, ImpositionCreditor impositionCreditor,
                                             List<String> failures) {
        if (businessUnitId == null || impositionCreditor == null) {
            return;
        }

        Long majorCreditorId = safeReadLong(docContext, impositionPath + ".major_creditor_id");
        boolean minorCreditorPresent = docContext.readOrNull(impositionPath + ".minor_creditor") != null;
        switch (impositionCreditor) {
            case CF -> validateCentralFundCreditor(businessUnitId, impositionPath, failures);
            case CPS -> validateProsecutionServiceCreditor(businessUnitId, impositionPath, failures);
            case NOT_CPS -> validateMajorOrMinorCreditor(businessUnitId, impositionPath, majorCreditorId,
                minorCreditorPresent, impositionCreditor, true, failures);
            case ANY -> validateMajorOrMinorCreditor(businessUnitId, impositionPath, majorCreditorId,
                minorCreditorPresent, impositionCreditor, false, failures);
        }
    }

    private void validateCentralFundCreditor(Short businessUnitId, String impositionPath, List<String> failures) {
        if (!creditorAccountRepository().existsByBusinessUnitIdAndCreditorAccountType(
            businessUnitId, CreditorAccountType.CF)) {
            failures.add(impositionPath
                + ".major_creditor_id: no central fund creditor account exists for business unit " + businessUnitId);
        }
    }

    private void validateProsecutionServiceCreditor(Short businessUnitId, String impositionPath,
                                                     List<String> failures) {
        if (!creditorAccountRepository().existsByBusinessUnitIdAndCreditorAccountTypeAndProsecutionService(
            businessUnitId, CreditorAccountType.MJ, true)) {
            failures.add(impositionPath
                + ".major_creditor_id: no prosecution service creditor account exists for business unit "
                + businessUnitId);
        }
    }

    private void validateMajorOrMinorCreditor(Short businessUnitId, String impositionPath, Long majorCreditorId,
                                               boolean minorCreditorPresent, ImpositionCreditor impositionCreditor,
                                               boolean excludeProsecutionService, List<String> failures) {
        if (majorCreditorId == null) {
            if (!minorCreditorPresent) {
                failures.add(impositionPath
                    + ".minor_creditor: a minor creditor or valid major creditor id is required for result creditor "
                    + "rule " + impositionCreditor.getLabel());
            }
            return;
        }

        boolean creditorAccountExists = excludeProsecutionService
            ? creditorAccountRepository()
            .existsByBusinessUnitIdAndCreditorAccountTypeAndProsecutionServiceAndMajorCreditorId(
                businessUnitId, CreditorAccountType.MJ, false, majorCreditorId)
            : creditorAccountRepository().existsByBusinessUnitIdAndCreditorAccountTypeAndMajorCreditorId(
                businessUnitId, CreditorAccountType.MJ, majorCreditorId);

        if (!creditorAccountExists) {
            failures.add(impositionPath + ".major_creditor_id: major creditor id " + majorCreditorId
                + " is not valid for business unit " + businessUnitId + " and result creditor rule "
                + impositionCreditor.getLabel());
        }
    }

    void validateOriginator(JsonPathUtil.DocContext docContext, List<String> failures) {
        String originatorId = safeReadString(docContext, "$.originator_id", null);
        String originatorName = safeReadString(docContext, "$.originator_name", null);
        DraftAccountType accountType = readDraftAccountType(docContext, failures);
        OriginatorType originatorType = readOriginatorType(docContext, failures);

        if (originatorId == null || originatorName == null || accountType == null || originatorType == null) {
            return;
        }

        OriginatorReferenceSource source = resolveOriginatorReferenceSource(originatorType, accountType);
        if (source == null) {
            failures.add("$.originator_type: unsupported originator/account type combination: originator_type "
                + originatorType.getLabel() + ", account_type " + accountType.getLabel());
            return;
        }

        Optional<String> referenceName = source == OriginatorReferenceSource.LOCAL_JUSTICE_AREA
            ? findLocalJusticeAreaName(originatorId)
            : findProsecutorName(originatorId);
        String referenceType = source == OriginatorReferenceSource.LOCAL_JUSTICE_AREA
            ? "local justice area" : "prosecutor";

        if (referenceName.isEmpty()) {
            failures.add("$.originator_id: " + referenceType + " id " + originatorId + DOES_NOT_EXIST);
            return;
        }

        if (!originatorName.equals(referenceName.get())) {
            failures.add("$.originator_name: originator name '" + originatorName + "' does not match "
                + referenceType + " name '" + referenceName.get() + "' for id " + originatorId);
        }
    }

    private DraftAccountType readDraftAccountType(JsonPathUtil.DocContext docContext, List<String> failures) {
        String accountTypeLabel = safeReadString(docContext, "$.account_type", null);
        if (accountTypeLabel == null) {
            return null;
        }
        try {
            return DraftAccountType.getByLabel(accountTypeLabel);
        } catch (IllegalArgumentException ignored) {
            failures.add("$.account_type: unsupported account type '" + accountTypeLabel + "'");
            return null;
        }
    }

    private OriginatorType readOriginatorType(JsonPathUtil.DocContext docContext, List<String> failures) {
        String originatorTypeLabel = safeReadString(docContext, "$.originator_type", null);
        if (originatorTypeLabel == null) {
            return null;
        }
        try {
            return OriginatorType.getByLabel(originatorTypeLabel);
        } catch (IllegalArgumentException ignored) {
            failures.add("$.originator_type: unsupported originator type '" + originatorTypeLabel + "'");
            return null;
        }
    }

    private OriginatorReferenceSource resolveOriginatorReferenceSource(OriginatorType originatorType,
                                                                       DraftAccountType accountType) {
        if (originatorType == OriginatorType.MAC_NEW_ACCOUNT) {
            if (accountType == DraftAccountType.FINE || accountType == DraftAccountType.CONFISCATION) {
                return OriginatorReferenceSource.LOCAL_JUSTICE_AREA;
            }
            return accountType == DraftAccountType.CONDITIONAL_CAUTION ? OriginatorReferenceSource.PROSECUTOR : null;
        }
        if (originatorType == OriginatorType.TRANSFER_IN_ACCOUNT) {
            if (accountType == DraftAccountType.FINE || accountType == DraftAccountType.CONFISCATION) {
                return OriginatorReferenceSource.LOCAL_JUSTICE_AREA;
            }
            return accountType == DraftAccountType.FIXED_PENALTY ? OriginatorReferenceSource.PROSECUTOR : null;
        }
        if (originatorType == OriginatorType.FIXED_PENALTY && accountType == DraftAccountType.FIXED_PENALTY) {
            return OriginatorReferenceSource.PROSECUTOR;
        }
        return null;
    }

    private enum OriginatorReferenceSource {
        LOCAL_JUSTICE_AREA,
        PROSECUTOR
    }
}
