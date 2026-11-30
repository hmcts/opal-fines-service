package uk.gov.hmcts.opal.authorisation.model;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.opal.common.user.authorisation.model.Permission;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionDescriptor;

/**
 * Fines-service specific permission catalogue. Each entry mirrors the ids maintained by the user service so that
 * {@link uk.gov.hmcts.opal.common.user.authorisation.model.UserState} can be queried using the shared
 * {@link PermissionDescriptor} contract.
 */
@Getter
@RequiredArgsConstructor
public enum FinesPermission implements PermissionDescriptor {
    CREATE_MANAGE_DRAFT_ACCOUNTS(1L, "Create Manage Draft Accounts"),
    ACCOUNT_ENQUIRY_NOTES(2L, "Account Enquiry - Account Notes"),
    ACCOUNT_ENQUIRY(3L, "Account Enquiry"),
    COLLECTION_ORDER(4L, "Collection Order"),
    CHECK_VALIDATE_DRAFT_ACCOUNTS(5L, "Check and Validate Draft Accounts"),
    SEARCH_AND_VIEW_ACCOUNTS(6L, "Search and View Accounts"),
    ACCOUNT_MAINTENANCE(7L, "Account Maintenance"),
    ADD_ACCOUNT_ACTIVITY_NOTES(8L, "Add account activity notes"),
    AMEND_PAYMENT_TERMS(9L, "Amend Payment Terms"),
    ENTER_ENFORCEMENT(10L, "Enter Enforcement"),
    VIEW_CREDITOR_BACS(11L, "View Creditor BACS"),
    ADD_AND_REMOVE_PAYMENT_HOLD(12L, "Add and Remove payment hold"),
    CONSOLIDATE(13L, "Consolidate"),
    OPERATIONAL_REPORT_BY_ENFORCEMENT(14L, "Operational report by enforcement"),
    OPERATIONAL_REPORT_BY_PAYMENTS(15L, "Operational report by payments"),
    PROCESS_AND_ALLOCATE_PAYMENTS(16L, "Process and Allocate Payments"),
    AUTO_ENFORCEMENT(17L, "Auto Enforcement"),
    ACCOUNT_MAINTENANCE_MINOR_CREDITOR(20L, "Account Maintenance - Minor Creditor"),
    MANAGE_ALTERNATE_PAYMENT_REFERENCES(24L, "Manage Alternate Payment References"),
    VIEW_SUSPENSE_ITEMS(25L, "View Suspense Items"),
    MANAGE_SUSPENSE_ITEMS(26L, "Manage Suspense Items"),
    REVERSE_PAYMENT_REPORT(28L, "Reversed Payments Report");

    /**
     * Convenience aggregate used by parts of the service that require both draft account permissions.
     */
    public static final FinesPermission[] DRAFT_ACCOUNT_PERMISSIONS = {
        CREATE_MANAGE_DRAFT_ACCOUNTS, CHECK_VALIDATE_DRAFT_ACCOUNTS
    };
    private final long id;
    private final String description;


    public static FinesPermission fromString(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Permission value cannot be null or blank");
        }
        try {
            return FinesPermission.valueOf(value);
        } catch (IllegalArgumentException e) {
            for (FinesPermission permission : values()) {
                if (permission.description.equals(value)) {
                    return permission;
                }
            }
            throw new IllegalArgumentException("Unknown FinesPermission: " + value, e);
        }
    }

    public Permission toCommonPermission() {
        return Permission.builder()
            .permissionId(id)
            .permissionName(description)
            .build();
    }
}
