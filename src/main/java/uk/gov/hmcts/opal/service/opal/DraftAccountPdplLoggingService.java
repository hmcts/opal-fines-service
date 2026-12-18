package uk.gov.hmcts.opal.service.opal;

import static uk.gov.hmcts.opal.util.JsonPathUtil.createDocContext;

import java.time.Clock;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.dto.PdplIdentifierType;
import uk.gov.hmcts.opal.entity.draft.DraftAccountEntity;
import uk.gov.hmcts.opal.exception.PdplLoggingException;
import uk.gov.hmcts.opal.logging.integration.dto.ParticipantIdentifier;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingCategory;
import uk.gov.hmcts.opal.logging.integration.dto.PersonalDataProcessingLogDetails;
import uk.gov.hmcts.opal.logging.integration.service.LoggingService;
import uk.gov.hmcts.opal.util.FeatureFlags;
import uk.gov.hmcts.opal.util.JsonPathUtil;

@Service
@Slf4j(topic = "opal.pdplLoggingService")
public class DraftAccountPdplLoggingService extends AbstractPdplLoggingService {

    private static final String JSON_DEFENDANT_TYPE = "$.defendant_type";
    private static final String JSON_MINOR_CREDITOR = "$..minor_creditor";
    private final PdplMessageBatcher messageBatcher;
    private final FeatureToggleApi featureToggleApi;

    public DraftAccountPdplLoggingService(LoggingService loggingService, Clock clock,
        PdplMessageBatcher messageBatcher, FeatureToggleApi featureToggleApi) {

        super(loggingService, clock);
        this.messageBatcher = messageBatcher;
        this.featureToggleApi = featureToggleApi;
    }

    public void pdplForDraftAccount(DraftAccountEntity entity, Action action, UserState userState) {
        JsonPathUtil.DocContext docContext = createDocContext(entity.getAccount(), "");

        Object dtRaw = docContext.read(JSON_DEFENDANT_TYPE);
        String defendantType = dtRaw == null ? "" : dtRaw.toString();

        if (defendantType.equalsIgnoreCase("company")) {
            return;
        }

        switch (defendantType) {
            case "adultOrYouthOnly" -> logForRole(entity, action, Role.DEFENDANT, userState);
            case "pgToPay" -> {
                logForRole(entity, action, Role.PARENT_OR_GUARDIAN, userState);
                logForRole(entity, action, Role.DEFENDANT, userState);
            }
            default -> handleUnknownDefendantType(defendantType,
                "Unable to determine PDPO participants for draft account due to unknown defendant_type");
        }

        if (hasAnyIndividualMinor(docContext)) {
            logForRole(entity, action, Role.MINOR_CREDITOR, userState);
        }
    }

    public void logForMultipleGets(List<DraftAccountEntity> draftAccountEntities, Action action, UserState userState) {
        if (draftAccountEntities == null || draftAccountEntities.isEmpty()) {
            return;
        }

        // Group entities by Role according to defendant_type and minor detection
        Map<Role, List<DraftAccountEntity>> entitiesByRole = new EnumMap<>(Role.class);

        for (DraftAccountEntity entity : draftAccountEntities) {
            if (entity == null || entity.getAccount() == null) {
                continue;
            }

            JsonPathUtil.DocContext docContext = createDocContext(entity.getAccount(), "");
            Object dtRaw = docContext.read(JSON_DEFENDANT_TYPE);
            String defendantType = dtRaw == null ? "" : dtRaw.toString();

            if (defendantType.equalsIgnoreCase("company")) {
                // skip companies entirely
                continue;
            }

            switch (defendantType) {
                case "adultOrYouthOnly" ->
                    addEntityToRoleList(entitiesByRole, Role.DEFENDANT, entity);

                case "pgToPay" -> {
                    addEntityToRoleList(entitiesByRole, Role.PARENT_OR_GUARDIAN, entity);
                    addEntityToRoleList(entitiesByRole, Role.DEFENDANT, entity);
                }

                default -> handleUnknownDefendantType(defendantType,
                    "Unable to determine PDPO participants for draft account due to unknown defendant_type: "
                        + defendantType);
            }

            if (hasAnyIndividualMinor(docContext)) {
                addEntityToRoleList(entitiesByRole, Role.MINOR_CREDITOR, entity);
            }
        }

        for (Map.Entry<Role, List<DraftAccountEntity>> entry : entitiesByRole.entrySet()) {
            Role role = entry.getKey();
            List<DraftAccountEntity> entitiesForRole = entry.getValue();

            if (entitiesForRole == null || entitiesForRole.isEmpty()) {
                continue;
            }

            List<ParticipantIdentifier> individuals = entitiesForRole.stream()
                .filter(Objects::nonNull)
                .filter(e -> e.getDraftAccountId() != null)
                .collect(Collectors.collectingAndThen(
                    Collectors.toMap(
                        e -> e.getDraftAccountId().toString(),
                        this::toParticipantIdentifier,
                        (existing, replacement) -> existing
                    ),
                    m -> new ArrayList<>(m.values())
                ));

            if (individuals.isEmpty()) {
                continue;
            }

            String businessIdentifier = action.formatFor(role);
            PersonalDataProcessingCategory category = action.getCategory();

            PersonalDataProcessingLogDetails details = buildLogDetails(
                businessIdentifier, category, individuals, null, userState.getUserId());
            for (PersonalDataProcessingLogDetails batch : messageBatcher.split(details)) {
                boolean queued;
                try {
                    queued = loggingService.personalDataAccessLogAsync(batch);
                } catch (RuntimeException exception) {
                    throw new PdplLoggingException("Unable to queue draft-account consultation PDPO logs", exception);
                }
                if (!queued) {
                    throw new PdplLoggingException("Unable to queue draft-account consultation PDPO logs");
                }
            }
        }
    }

    private void logForRole(DraftAccountEntity entity, Action action, Role role, UserState userState) {
        String businessIdentifier = action.formatFor(role);

        ParticipantIdentifier individuals = ParticipantIdentifier.builder()
            .identifier(entity.getDraftAccountId().toString())
            .type(PdplIdentifierType.DRAFT_ACCOUNT)
            .build();

        logPdpl(businessIdentifier,
            action.getCategory(),
            List.of(individuals),
            null, userState);
    }

    private boolean hasAnyIndividualMinor(JsonPathUtil.DocContext docContext) {
        List<Map<String, Object>> minorCreditors = docContext.read(JSON_MINOR_CREDITOR);
        if (minorCreditors == null || minorCreditors.isEmpty()) {
            return false;
        }

        return minorCreditors.stream()
            .filter(Objects::nonNull)
            .map(m -> m.get("company_flag"))
            .anyMatch(flag -> !Boolean.TRUE.equals(flag));
    }

    private void addEntityToRoleList(Map<Role, List<DraftAccountEntity>> map, Role role, DraftAccountEntity entity) {
        map.computeIfAbsent(role, r -> new ArrayList<>()).add(entity);
    }

    private void handleUnknownDefendantType(String defendantType, String failureMessage) {
        if (featureToggleApi.isFeatureEnabledWithPropertyValueDefault(
            FeatureFlags.RELEASE_1A_1_3, FeatureFlags.RELEASE_1A_1_3_ENABLED_PROPERTY, false)) {
            throw new PdplLoggingException(failureMessage);
        }

        log.error("Unknown defendant_type '{}', skipping defendant/pg logs", defendantType);
    }

    private ParticipantIdentifier toParticipantIdentifier(DraftAccountEntity e) {
        return ParticipantIdentifier.builder()
            .identifier(e.getDraftAccountId().toString())
            .type(PdplIdentifierType.DRAFT_ACCOUNT)
            .build();
    }

    public enum Role {
        DEFENDANT("Defendant"),
        PARENT_OR_GUARDIAN("Parent or Guardian"),
        MINOR_CREDITOR("Minor Creditor");

        private final String label;

        Role(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }
    }

    public enum Action {
        SUBMIT("Submit Draft Account - %s", PersonalDataProcessingCategory.COLLECTION),
        RESUBMIT("Re-submit Draft Account - %s", PersonalDataProcessingCategory.COLLECTION),
        REPLACE("Update Draft Account - %s", PersonalDataProcessingCategory.COLLECTION),
        GET("Get Draft Account - %s", PersonalDataProcessingCategory.CONSULTATION);

        private final String template;

        @Getter
        private final PersonalDataProcessingCategory category;

        Action(String template, PersonalDataProcessingCategory category) {
            this.template = template;
            this.category = category;
        }

        public String formatFor(Role role) {
            return String.format(template, role.label());
        }

    }

}
