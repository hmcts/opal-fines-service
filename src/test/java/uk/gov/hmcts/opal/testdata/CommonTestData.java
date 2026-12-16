package uk.gov.hmcts.opal.testdata;

import java.util.Set;
import uk.gov.hmcts.opal.common.user.authorisation.model.BusinessUnitUserV2;
import uk.gov.hmcts.opal.common.user.authorisation.model.PermissionV2;

public class CommonTestData {

    private CommonTestData() {
        // Utility class, prevent instantiation
    }

    public static BusinessUnitUserV2 businessUnitUserWithPermission(String businessUnitId, PermissionV2 permission) {
        return new BusinessUnitUserV2(
            "buUserId-1",
            Short.parseShort(businessUnitId),
            Set.of(permission)
        );
    }

}
