package uk.gov.hmcts.opal.exception;

import lombok.Getter;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;

@Getter
public class RequiredPermissionException extends RuntimeException {

    private final PermissionV2 permission;

    public RequiredPermissionException(PermissionV2 permission) {
        super("User requires permission: " + permission.getPermissionName());
        this.permission = permission;
    }
}
