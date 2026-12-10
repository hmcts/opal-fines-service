package uk.gov.hmcts.opal.service.opal;

import static uk.gov.hmcts.opal.util.VersionUtils.verifyIfMatch;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import java.math.BigInteger;
import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.opal.common.spring.security.OpalJwtAuthenticationToken;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUser;
import uk.gov.hmcts.opal.authorisation.model.FinesPermission;
import uk.gov.hmcts.opal.common.launchdarkly.service.FeatureToggleApi;
import uk.gov.hmcts.opal.common.user.authorisation.exception.PermissionNotAllowedException;
import uk.gov.hmcts.opal.common.user.authorisation.model.UserState;
import uk.gov.hmcts.opal.common.util.SecurityUtil;
import uk.gov.hmcts.opal.entity.AssociatedRecordType;
import uk.gov.hmcts.opal.entity.NoteEntity;
import uk.gov.hmcts.opal.entity.NoteType;
import uk.gov.hmcts.opal.entity.SuspenseItemEntity;
import uk.gov.hmcts.opal.entity.defendantaccount.DefendantAccountEntity;
import uk.gov.hmcts.opal.exception.ResourceConflictException;
import uk.gov.hmcts.opal.generated.model.AddNoteRequestNotes;
import uk.gov.hmcts.opal.generated.model.NoteCommon;
import uk.gov.hmcts.opal.repository.CreditorAccountRepository;
import uk.gov.hmcts.opal.repository.NoteRepository;
import uk.gov.hmcts.opal.repository.SuspenseItemRepository;
import uk.gov.hmcts.opal.service.AccountNoteContext;
import uk.gov.hmcts.opal.service.AccountNoteContextFactory;
import uk.gov.hmcts.opal.service.iface.NotesServiceInterface;
import uk.gov.hmcts.opal.service.persistence.DefendantAccountRepositoryService;
import uk.gov.hmcts.opal.util.HasAssociatedRecordType;
import uk.gov.hmcts.opal.util.PermissionUtil;
import uk.gov.hmcts.opal.util.FeatureFlags;
import uk.gov.hmcts.opal.util.Versioned;

@Service
@Slf4j(topic = "opal.OpalNotesService")
@RequiredArgsConstructor
public class OpalNotesService implements NotesServiceInterface {

    private final NoteRepository repository;
    private final DefendantAccountRepositoryService defendantAccountRepositoryService;
    private final CreditorAccountRepository creditorAccountRepository;
    private final SuspenseItemRepository suspenseItemRepository;
    private final AccountNoteContextFactory accountNoteContextFactory;
    private final Clock clock;
    private final FeatureToggleApi featureToggleApi;

    private final EntityManager entityManager;

    @Override
    @Transactional
    public String addNote(AddNoteRequestNotes req, String ifMatch, UserState user, Short businessUnitId) {
        AccountNoteContext target = accountNoteContextFactory.from(req.getActivityNote());
        if (target.associatedRecordType() == AssociatedRecordType.SUSPENSE_ITEMS
            && !target.businessUnitId().equals(businessUnitId)) {
            throw new AccessDeniedException("Suspense item does not belong to the provided business unit");
        }
        return addNote(req, ifMatch, user, target);
    }

    @Transactional
    public <T extends Versioned & HasAssociatedRecordType> void addNote(
        NoteType noteType,
        T associatedRecord,
        String noteText,
        Short businessUnitId
    ) {
        OpalJwtAuthenticationToken token = SecurityUtil.getOpalJwtAuthenticationTokenForCurrentUser();
        BusinessUnitUser businessUnitUser = PermissionUtil.getRequiredBusinessUnitUser(
            token.getUserState(),
            businessUnitId
        );

        NoteEntity note = new NoteEntity(noteType, noteText, associatedRecord.getAssociatedRecordType(),
            String.valueOf(associatedRecord.getId()));
        note.setPostedDate(LocalDateTime.now(clock));
        note.setPostedByUsername(token.getUsername());
        note.setBusinessUnitUserId(businessUnitUser.getBusinessUnitUserId());

        repository.save(note);
        if (associatedRecord instanceof DefendantAccountEntity defendantAccountEntity) {
            defendantAccountRepositoryService.incrementVersionNumber(defendantAccountEntity);
        }
    }

    @Transactional
    public String addNote(AddNoteRequestNotes req, String ifMatch, UserState user, AccountNoteContext target) {
        log.info(":OpalAddNote");

        final Versioned account = getAccountAndVerifyVersion(target, ifMatch);

        NoteCommon requestNote = req.getActivityNote();

        String businessUnitUserId;
        if (target.associatedRecordType() == AssociatedRecordType.SUSPENSE_ITEMS) {
            businessUnitUserId = PermissionUtil.getRequiredBusinessUnitUser(user, target.businessUnitId())
                .getBusinessUnitUserId();
        } else {
            businessUnitUserId = isPostingUserIdEnabled()
                ? getBusinessUnitUserId(user, target.businessUnitId())
                : target.businessUnitId().toString();
        }

        NoteEntity note = new NoteEntity();
        note.setNoteText(requestNote.getNoteText());
        note.setNoteType(NoteType.valueOf(requestNote.getNoteType().getValue()));
        note.setAssociatedRecordId(requestNote.getRecordId());
        note.setAssociatedRecordType(target.associatedRecordType());
        note.setBusinessUnitUserId(businessUnitUserId);
        note.setPostedDate(LocalDateTime.now(clock));
        note.setPostedByUsername(user.getDisplayName());

        NoteEntity entity = repository.save(note);
        incrementAccountVersion(target, account);

        return entity.getNoteId().toString();
    }

    private void incrementAccountVersion(AccountNoteContext target, Versioned account) {
        if (target.associatedRecordType() == AssociatedRecordType.DEFENDANT_ACCOUNTS) {
            defendantAccountRepositoryService.incrementVersionNumber(target.accountId(), account.getVersion());
        } else if (target.associatedRecordType() == AssociatedRecordType.CREDITOR_ACCOUNTS) {
            incrementVersionNumber(target.accountId(), account.getVersion());
        } else if (account instanceof SuspenseItemEntity item) {
            item.setVersionNumber(item.getVersion().longValueExact() + 1);
        }
    }

    private void incrementVersionNumber(Long creditorAccountId, BigInteger expectedVersion) {
        entityManager.flush();

        int rowsUpdated = expectedVersion == null ? 0 :
            creditorAccountRepository.incrementVersionNumber(creditorAccountId, expectedVersion.longValueExact());

        if (rowsUpdated == 0) {
            throw new ResourceConflictException(
                "CreditorAccountEntity",
                creditorAccountId,
                "Version has changed since it was last read",
                null
            );
        }
    }

    private Versioned getAccountAndVerifyVersion(AccountNoteContext target, String ifMatch) {
        Versioned account = switch (target.associatedRecordType()) {
            case DEFENDANT_ACCOUNTS -> defendantAccountRepositoryService
                .getDefendantAccountByIdForUpdate(target.accountId());
            case CREDITOR_ACCOUNTS -> creditorAccountRepository.findByCreditorAccountIdForUpdate(target.accountId())
                .orElseThrow(() -> accountNotFound(target.accountId()));
            case SUSPENSE_ITEMS -> suspenseItemRepository.findBySuspenseItemId(target.accountId())
                .orElseThrow(() -> new EntityNotFoundException(
                    "Suspense item %s not found".formatted(target.accountId())));
            default -> throw new IllegalArgumentException(
                "Record type %s is not supported".formatted(target.associatedRecordType())
            );
        };

        verifyIfMatch(account, ifMatch, target.accountId(), "addNote");
        return account;
    }

    private EntityNotFoundException accountNotFound(Long creditorAccountId) {
        return new EntityNotFoundException("Account %s not found".formatted(creditorAccountId));
    }

    private String getBusinessUnitUserId(UserState user, Short businessUnitId) {
        return user.getBusinessUnitUserForBusinessUnit(businessUnitId)
            .map(BusinessUnitUser::getBusinessUnitUserId)
            .filter(id -> !id.isBlank())
            .orElseThrow(() ->
                new PermissionNotAllowedException(businessUnitId, FinesPermission.ADD_ACCOUNT_ACTIVITY_NOTES));
    }

    private boolean isPostingUserIdEnabled() {
        boolean enabled = featureToggleApi.isFeatureEnabledWithPropertyValueDefault(FeatureFlags.RELEASE_1B_1_2,
            FeatureFlags.RELEASE_1B_1_2_ENABLED_PROPERTY, false);
        if (!enabled) {
            log.debug(":isPostingUserIdEnabled: posting User ID disabled because {} is disabled",
                FeatureFlags.RELEASE_1B_1_2);
        }
        return enabled;
    }
}
