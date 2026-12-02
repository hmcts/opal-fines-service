package uk.gov.hmcts.opal.entity.projection;

import uk.gov.hmcts.opal.entity.PartyEntity;
import uk.gov.hmcts.opal.entity.businessunit.BusinessUnitEntity;
import uk.gov.hmcts.opal.entity.creditoraccount.CreditorAccountEntity;
import uk.gov.hmcts.opal.entity.imposition.ImpositionEntity;
import uk.gov.hmcts.opal.entity.majorcreditor.MajorCreditorLegacyEntity;
import uk.gov.hmcts.opal.entity.offence.OffenceLegacyEntity;
import uk.gov.hmcts.opal.entity.result.ResultLegacyEntity;

public record DocumentImpositionData(ImpositionEntity imposition, ResultLegacyEntity result,
                                     OffenceLegacyEntity offence,
                                     CreditorAccountEntity creditorAccount, MajorCreditorLegacyEntity majorCreditor,
                                     PartyEntity minorCreditor, BusinessUnitEntity accountBusinessUnit,
                                     BusinessUnitEntity codeBusinessUnit) {

    public DocumentImpositionData(ImpositionEntity imposition, ResultLegacyEntity result, OffenceLegacyEntity offence,
        CreditorAccountEntity creditorAccount, MajorCreditorLegacyEntity majorCreditor,
        PartyEntity minorCreditor) {
        this(imposition, result, offence, creditorAccount, majorCreditor, minorCreditor, null, null);
    }
}
