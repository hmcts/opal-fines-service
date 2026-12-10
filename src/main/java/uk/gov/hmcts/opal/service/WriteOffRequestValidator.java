package uk.gov.hmcts.opal.service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import uk.gov.hmcts.opal.dto.WriteOffCommand;
import uk.gov.hmcts.opal.dto.WriteOffCommand.ImpositionAmount;
import uk.gov.hmcts.opal.generated.model.WriteOffImpositionAmountDefendantAccount;
import uk.gov.hmcts.opal.generated.model.WriteOffImpositionsRequestDefendantAccount;
import uk.gov.hmcts.opal.util.VersionUtils;

@Component
public class WriteOffRequestValidator {

    private static final Set<String> CATEGORIES = Set.of("ADMIN", "JUDICIAL");

    public WriteOffCommand validate(String ifMatch, WriteOffImpositionsRequestDefendantAccount request) {
        long expectedVersion = VersionUtils.extractNonNegativeLongVersion(ifMatch)
            .orElseThrow(() -> badRequest("If-Match must contain a valid account version."));
        String category = normaliseCategory(request.getCategory());
        List<ImpositionAmount> impositions = validateImpositions(request.getActionType(), request.getImpositions());

        return new WriteOffCommand(expectedVersion, category, request.getWriteOffCodeId(),
            request.getWriteOffDetails(), impositions);
    }

    private static String normaliseCategory(String category) {
        if (category == null) {
            throw badRequest("Select an Admin or Judicial write-off category.");
        }

        String normalisedCategory = category.toUpperCase(Locale.ROOT);
        if (!CATEGORIES.contains(normalisedCategory)) {
            throw badRequest("Select an Admin or Judicial write-off category.");
        }
        return normalisedCategory;
    }

    private static List<ImpositionAmount> validateImpositions(
        String actionType, List<WriteOffImpositionAmountDefendantAccount> impositions
    ) {
        if ("full".equalsIgnoreCase(actionType)) {
            if (impositions != null) {
                throw badRequest("Omit impositions for a full write-off.");
            }
            return List.of();
        }
        if (!"partial".equalsIgnoreCase(actionType)) {
            throw badRequest("Select a full or partial write-off.");
        }
        if (impositions == null || impositions.isEmpty()) {
            throw badRequest("Select at least one imposition for a partial write-off.");
        }

        Set<Long> selectedIds = new HashSet<>();
        List<ImpositionAmount> pairs = new ArrayList<>(impositions.size());
        for (WriteOffImpositionAmountDefendantAccount selection : impositions) {
            if (selection == null || selection.getImpositionId() == null) {
                throw badRequest("Each selection must identify an imposition.");
            }
            long impositionId = selection.getImpositionId();
            if (!selectedIds.add(impositionId)) {
                throw badRequest("Select each imposition only once.");
            }
            BigDecimal amount = selection.getWriteOffAmount();
            if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
                throw badRequest("Each write-off amount must be positive and in whole pence.");
            }
            pairs.add(new ImpositionAmount(impositionId, amount));
        }
        return pairs;
    }

    private static ResponseStatusException badRequest(String detail) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, detail);
    }
}
